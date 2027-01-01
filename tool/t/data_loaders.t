use strict;
use warnings;
use Cwd qw(getcwd);
use DBI;
use File::Temp qw(tempdir);
use FindBin;
use IO::Compress::Gzip qw(gzip);
use IPC::Open3;
use Test::More;

my $dir = tempdir( CLEANUP => 1 );

sub run_loader {
    my ( $loader, @args ) = @_;
    my $pid = open3( undef, my $log, undef, $^X, "-I$dir", "$FindBin::Bin/../$loader.pl", @args );
    my @lines = <$log>;
    waitpid $pid, 0;
    return ( $?, join( "", @lines ) );
}

sub import_obstacles {
    open my $file, ">", "$dir/DOF.DAT" or die $!;
    print $file join( "\r\n", @_, "" );
    close $file or die $!;
    return run_loader( "load_dof", $dir, "$dir/dof.db" );
}

my @header = ( "  CURRENCY DATE = 12/18/26", "LATITUDE", "OAS#", "-" x 127 );
my $row = "01-001307 O US AL DAUPHIN ISLAND   30 10 45.00N 088 04 39.00W RIG                1 00236 00236 R 5 D M 1990ASO01578OE C 2014138";
my $deleted = $row;
substr( $deleted, 118, 1 ) = "D";

my ( $status, $log ) = import_obstacles( @header, $row, $deleted );
is( $status, 0, "Load active obstacles" ) or die $log;
my $db = DBI->connect( "dbi:SQLite:dbname=$dir/dof.db", "", "", { RaiseError => 1 } );
is_deeply( $db->selectall_arrayref( "SELECT currency_date, records FROM dof_source" ),
    [["2026-12-18", 1]], "Keep the source date and expected count excluding deletions" );
is( $db->selectrow_array( "SELECT count(*) FROM dof" ), 1, "Skip deleted records" );

for my $case (
    [ "missing date", "no date", @header[1..3], $row ],
    [ "invalid date", "CURRENCY DATE = 02/30/26", @header[1..3], $row ],
    [ "incomplete header", @header[0..2] ],
    [ "no records", @header ],
    [ "only deletions", @header, $deleted ],
    [ "partial last record", @header, $row, $row, substr( $row, 0, 100 ) ],
) {
    my ( $reason, @lines ) = @$case;
    my ( $result, $message ) = import_obstacles( @lines );
    ok( $result >> 8 && !( $result & 127 ), "Reject $reason" ) or diag $message;
}
is( $db->selectrow_array( "SELECT count(*) FROM dof" ), 1, "Failed import rolls back all rows" );
$db->disconnect;

# A write failure must stop the import even when every obstacle is readable.
$db = DBI->connect( "dbi:SQLite:dbname=$dir/dof.db", "", "", { RaiseError => 1 } );
$db->do( "DROP TABLE android_metadata" );
$db->do( "CREATE VIEW android_metadata AS SELECT 'en_US' AS locale" );
$db->disconnect;
( $status, $log ) = import_obstacles( @header, $row );
ok( $status >> 8 && !( $status & 127 ), "Stop on a failed SQLite statement" ) or diag $log;
like( $log, qr/android_metadata/, "Identify the failed write" );

# The library loader reads its CSV from the working directory.
my $cwd = getcwd();
chdir $dir or die $!;
open my $csv, ">", "library_data.csv" or die $!;
print $csv "category,filename,description,edition,author\nregs,aim.pdf,AIM,2026,FAA\n";
close $csv or die $!;
mkdir "regs" or die $!;
open my $pdf, ">", "regs/aim.pdf.gz" or die $!;
print $pdf "document";
close $pdf or die $!;
( $status, $log ) = run_loader( "load_library", $dir, "$dir/library.db" );
is( $status, 0, "Close a completed library import cleanly" ) or die $log;
unlink "regs/aim.pdf.gz" or die $!;
( $status, $log ) = run_loader( "load_library", $dir, "$dir/library.db" );
ok( $status >> 8 && !( $status & 127 ), "Fail the import for a missing document" ) or diag $log;
chdir $cwd or die $!;
$db = DBI->connect( "dbi:SQLite:dbname=$dir/library.db", "", "", { RaiseError => 1 } );
is( $db->selectrow_array( "SELECT DOWNLOAD_SIZE FROM library" ), 8, "Keep the previous library on failure" );
$db->disconnect;

# Fail a real SQLite update from each time zone source, with no network access.
my $current = "$dir/airports.db";
my $cache = "$dir/previous.db";
for my $path ( $current, $cache ) {
    my $airports = DBI->connect( "dbi:SQLite:dbname=$path", "", "", { RaiseError => 1 } );
    $airports->do( "CREATE TABLE airports (SITE_NUMBER, TIMEZONE_ID, REF_LATTITUDE_DEGREES, REF_LONGITUDE_DEGREES)" );
    $airports->do( "INSERT INTO airports VALUES ('123', ?, 38, -104)", undef,
        $path eq $cache ? "America/Denver" : undef );
    $airports->do( "CREATE TRIGGER reject_update BEFORE UPDATE ON airports
                    BEGIN SELECT RAISE(ABORT, 'time zone write failed'); END" );
    $airports->disconnect;
}

mkdir "$dir/LWP" or die $!;
open my $stub, ">", "$dir/LWP/Simple.pm" or die $!;
print $stub <<'STUB';
package LWP::Simple;
use Exporter 'import';
our @EXPORT = qw(get getstore);
sub get { return $ENV{TEST_GEONAMES_BODY} }
sub getstore { return -f $_[1] ? 200 : 404 }
1;
STUB
close $stub or die $!;

local $ENV{TEST_GEONAMES_BODY} = '{"timezoneId":"America/Denver"}';
for my $source ( "cached", "geonames" ) {
    my ( $result, $message ) = run_loader( "${source}_tz_lookup", $current, $cache );
    ok( $result >> 8 && !( $result & 127 ), "Reject $source time zone write failure" ) or diag $message;
    like( $message, qr/time zone write failed/, "Report the SQLite error for $source updates" );
}

$ENV{TEST_GEONAMES_BODY} = "Service unavailable";
( $status, $log ) = run_loader( "geonames_tz_lookup", $current );
is( $status, 0, "Online lookup outage remains optional" ) or diag $log;
like( $log, qr/GeoNames unavailable/, "Report the service outage" );

# Import weather station names through the compressed feed into the table FlightIntel reads.
my $stations = <<'XML';
<response><data>
  <Station><station_id>KADW</station_id><site> Andrews  AFB </site>
    <country>US</country><site_type><METAR/><TAF/></site_type></Station>
  <Station><station_id>KEOD</station_id><site>Fort Campbell Arpt(AAF)</site>
    <country>US</country><site_type><METAR/></site_type></Station>
  <Station><station_id>KJFK</station_id><site>New York/JF Kennedy Intl</site>
    <country>US</country><site_type><TAF/></site_type></Station>
  <Station><station_id>KORD</station_id><site>Chicago/O'Hare Intl</site>
    <country>US</country><site_type><METAR/></site_type></Station>
  <Station><station_id>CWTI</station_id><site>Triple IL LH</site>
    <country>CA</country><site_type><METAR/></site_type></Station>
</data></response>
XML
gzip \$stations => "$dir/wx_stations.xml.gz" or die $IO::Compress::Gzip::GzipError;
( $status, $log ) = run_loader( "load_wx_stations", $dir, "$dir/weather.db" );
is( $status, 0, "Load weather stations from the offline feed" ) or die $log;
$db = DBI->connect( "dbi:SQLite:dbname=$dir/weather.db", "", "", { RaiseError => 1 } );
is_deeply( $db->selectall_arrayref( "SELECT STATION_ID, STATION_NAME, STATION_SITE_TYPES FROM wxs ORDER BY STATION_ID" ), [
    [ "CWTI", "Triple IL LH", "METAR" ],
    [ "KADW", "Andrews AFB", "METAR TAF" ],
    [ "KEOD", "Fort Campbell Arpt(AAF)", "METAR" ],
    [ "KJFK", "New York/JF Kennedy Intl", "TAF" ],
    [ "KORD", "Chicago/O'Hare Intl", "METAR" ],
], "Keep weather station abbreviations and mixed case while normalizing whitespace" );
$db->disconnect;

done_testing();

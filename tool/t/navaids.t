use strict;
use warnings;
use DBI;
use File::Temp qw(tempdir);
use FindBin;
use Test::More;

# Run the actual fixed-width loader against two NDBs that share an identifier.
my $dir = tempdir( CLEANUP => 1 );
for my $file (qw(APT TWR AWOS ILS AFF WXL COM)) {
    open my $empty, '>', "$dir/$file.txt" or die $!;
    close $empty;
}

sub station {
    my ( $ident, $type, $city, $volumes ) = @_;
    my $record = ' ' x 800;
    substr( $record, 0, 28 ) = sprintf "NAV1%-4s%-20s", $ident, $type;
    substr( $record, 42, 30 ) = sprintf "%-30s", $city;
    substr( $record, 72, 40 ) = sprintf "%-40s", $city;
    substr( $record, 385, 11 ) = '144000.000N';
    substr( $record, 410, 11 ) = '270000.000W';
    substr( $record, 576, 4 ) = $volumes;
    return "$record\n";
}

open my $nav, '>', "$dir/NAV.txt" or die $!;
print $nav station( 'AA', 'NDB', 'FIRST', '    ' );
printf $nav "NAV2%-4s%-20s%-600s\n", 'AA', 'NDB', 'FIRST ONLY';
print $nav station( 'AA', 'NDB', 'SECOND', '    ' );
print $nav station( 'XYZ', 'VOR/DME', 'THIRD', 'VLDH' );
close $nav;

open my $loader, '-|', $^X, "$FindBin::Bin/../load_fadds.pl", $dir, "$dir/test.db" or die $!;
my @log = <$loader>;
close $loader or die "FADDS import failed: @log";

my $db = DBI->connect( "dbi:SQLite:dbname=$dir/test.db", "", "", { RaiseError => 1 } );
is_deeply(
    $db->selectall_arrayref( "SELECT a._id, b.REMARK_TEXT FROM nav1 a LEFT JOIN nav2 b " .
        "ON a._id = b.NAV1_ROW_ID WHERE a.NAVAID_ID = 'AA' ORDER BY a._id" ),
    [[1, 'FIRST ONLY'], [2, undef]], 'Each remark belongs to its preceding station'
);
is_deeply(
    $db->selectrow_arrayref( "SELECT PROTECTED_FREQUENCY_ALTITUDE, DME_SERVICE_VOLUME " .
        "FROM nav1 WHERE NAVAID_ID = 'XYZ'" ),
    ['VL', 'DH'], 'VOR and DME preserve their separate two-character volumes'
);
$db->disconnect();
done_testing();

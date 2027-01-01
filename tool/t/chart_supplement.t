use strict;
use warnings;
use DBI;
use File::Temp qw(tempdir);
use FindBin;
use IPC::Open3;
use Test::More;

my $dir = tempdir( CLEANUP => 1 );
sub import_supplement {
    my $pid = open3( undef, my $log, undef, $^X, "$FindBin::Bin/../load_dafd_metadata.pl",
        "24DEC2026", $dir, "$dir/test.db" );
    my @lines = <$log>;
    waitpid $pid, 0;
    return ( $?, join( "", @lines ) );
}

open my $xml, '>', "$dir/afd_24DEC2026.xml" or die $!;
print $xml <<'XML';
<airports from_edate="0901Z 12/24/26" to_edate="0901Z 02/18/27">
  <location state="OHIO">
    <airport><aptid>CVG</aptid><pages>
      <pdf>ec_274_24DEC2026.pdf</pdf>
      <pdf>ec_CVG_notices_24DEC2026.pdf</pdf>
      <pdf>ec_CVG_notices_24DEC2026.pdf</pdf>
      <pdf>  </pdf>
    </pages></airport>
    <airport><aptid/><pages><pdf>navaid.pdf</pdf></pages></airport>
    <airport><aptid>ABC</aptid><pages><pdf>ec_274_24DEC2026.pdf</pdf></pages></airport>
  </location>
  <location state="KENTUCKY">
    <airport><aptid>CVG</aptid><pages>
      <pdf>se_274_24DEC2026.pdf</pdf>
      <pdf>se_CVG_notices_24DEC2026.pdf</pdf>
    </pages></airport>
  </location>
</airports>
XML
close $xml;

my ( $status, $log ) = import_supplement();
is( $status, 0, "Import the airport listings" ) or die $log;

my $db = DBI->connect( "dbi:SQLite:dbname=$dir/test.db", "", "", { RaiseError => 1 } );
is_deeply(
    $db->selectrow_arrayref( "SELECT AFD_CYCLE, FROM_DATE, TO_DATE FROM cycle" ),
    ['24DEC2026', '0901Z 12/24/26', '0901Z 02/18/27'], 'Keep the published interval'
);
is_deeply(
    $db->selectall_arrayref( "SELECT STATE, FAA_CODE, PDF_NAME FROM dafd ORDER BY _id" ),
    [
        ['OHIO', 'CVG', 'ec_274_24DEC2026.pdf'],
        ['OHIO', 'CVG', 'ec_CVG_notices_24DEC2026.pdf'],
        ['OHIO', 'ABC', 'ec_274_24DEC2026.pdf'],
        ['KENTUCKY', 'CVG', 'se_274_24DEC2026.pdf'],
        ['KENTUCKY', 'CVG', 'se_CVG_notices_24DEC2026.pdf'],
    ], 'Keep distinct PDFs in publication order per listing, including shared and regional pages'
);
is( $db->selectrow_array( "SELECT PDF_NAME FROM dafd WHERE FAA_CODE = 'CVG' LIMIT 1" ),
    'ec_274_24DEC2026.pdf', 'Existing clients still find the main page first' );

my $header = '<airports from_edate="0901Z 12/24/26" to_edate="0901Z 02/18/27">';
my $original = $db->selectall_arrayref( "SELECT * FROM dafd ORDER BY _id" );
for my $invalid (
    '<airports/>',
    "$header</airports>",
    $header . '<location state="OHIO"><airport><aptid>ABC</aptid><pages><pdf>partial.pdf</pdf></pages></airport>',
) {
    open my $replacement, '>', "$dir/afd_24DEC2026.xml" or die $!;
    print $replacement $invalid;
    close $replacement;
    my ( $result, $message ) = import_supplement();
    ok( $result >> 8 && !( $result & 127 ), "Reject incomplete input without crashing" ) or diag $message;
    is_deeply( $db->selectall_arrayref( "SELECT * FROM dafd ORDER BY _id" ), $original,
        'A failed import leaves the previous index intact' );
}
$db->disconnect();
done_testing();

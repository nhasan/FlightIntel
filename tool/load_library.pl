#!/usr/bin/perl

#/*
# * FlightIntel for Pilots
# *
# * Copyright 2012-2019 Hasan <nhasan@nadmm.com>
# *
# * This program is free software: you can redistribute it and/or modify
# * it under the terms of the GNU General Public License as published by
# * the Free Software Foundation, either version 3 of the License, or
# * (at your option) any later version.
# *
# * This program is distributed in the hope that it will be useful,
# * but WITHOUT ANY WARRANTY; without even the implied warranty of
# * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
# * GNU General Public License for more details.
# *
# * You should have received a copy of the GNU General Public License
# * along with this program.  If not, see <http://www.gnu.org/licenses/>.
# */

use strict;
use DBI;
use Text::CSV qw( csv );

my $base = shift @ARGV;
my $dbfile = shift @ARGV;

my $infile = "library_data.csv";
my $rows = csv( in => $infile, headers => "auto" );

my $dbh = DBI->connect( "dbi:SQLite:dbname=$dbfile", "", "", { RaiseError => 1, PrintError => 0 } );

$dbh->do( "PRAGMA page_size=4096" );
$dbh->begin_work;

my $create_metadata_table = "CREATE TABLE android_metadata ( locale TEXT );";
my $insert_metadata_record = "INSERT INTO android_metadata VALUES ( 'en_US' );";

$dbh->do( "DROP TABLE IF EXISTS android_metadata" );
$dbh->do( $create_metadata_table );
$dbh->do( $insert_metadata_record );

my $create_categories_table = "CREATE TABLE bookcategories ("
        ."_id INTEGER PRIMARY KEY AUTOINCREMENT, "
        ."CATEGORY_CODE TEXT, "
        ."CATEGORY_NAME TEXT"
        .")";

my $insert_categories_record = "INSERT INTO bookcategories ("
        ."CATEGORY_CODE, "
        ."CATEGORY_NAME"
        .") VALUES ("
        ."?, ?"
        .")";

my $create_library_table = "CREATE TABLE library ("
        ."_id INTEGER PRIMARY KEY AUTOINCREMENT, "
        ."CATEGORY_CODE TEXT, "
        ."BOOK_NAME TEXT, "
        ."BOOK_DESC TEXT, "
        ."EDITION TEXT, "
        ."AUTHOR TEXT, "
        ."DOWNLOAD_SIZE INTEGER, "
        ."FLAG TEXT"
        .")";

my $insert_library_record = "INSERT INTO library ("
        ."CATEGORY_CODE, "
        ."BOOK_NAME, "
        ."BOOK_DESC, "
        ."EDITION, "
        ."AUTHOR, "
        ."DOWNLOAD_SIZE, "
        ."FLAG"
        .") VALUES ("
        ."?, ?, ?, ?, ?, ?, ?"
        .")";

$dbh->do( "DROP TABLE IF EXISTS bookcategories" );
$dbh->do( $create_categories_table );
my $sth_categories = $dbh->prepare( $insert_categories_record );

$sth_categories->execute( "handbooks", "HANDBOOKS" );
$sth_categories->execute( "manuals", "MANUALS" );
$sth_categories->execute( "periodicals", "PERIODICALS" );
$sth_categories->execute( "safety", "SAFETY" );
$sth_categories->execute( "regs", "REGULATIONS" );
$sth_categories->execute( "risk", "RISK MANAGEMENT" );
$sth_categories->execute( "circular", "ADVISORY CIRCULARS" );
$sth_categories->execute( "testguide", "TRAINING" );
$sth_categories->execute( "pts", "PTS" );
$sth_categories->execute( "misc", "MISCELLANEOUS" );
$sth_categories->execute( "canada", "CANADA" );

$dbh->do( "DROP TABLE IF EXISTS library" );
$dbh->do( $create_library_table );
$dbh->do( "CREATE INDEX idx_library_book on library ( CATEGORY_CODE, BOOK_NAME );" );
my $sth_library = $dbh->prepare( $insert_library_record );

foreach my $row ( @$rows ) {
    my $path = "$base/$row->{category}/$row->{filename}.gz";
    my $size = -s $path;
    die "Missing or empty document: $path\n" unless $size;
    $sth_library->execute( @$row{qw(category filename description edition author)}, $size, undef );
}

$dbh->commit;
$dbh->disconnect;

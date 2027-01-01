#!/usr/bin/perl

#/*
# * FlightIntel for Pilots
# *
# * Copyright 2011-2012 Nadeem Hasan <nhasan@nadmm.com>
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
use LWP::Simple;
use JSON;

# Current database
my $dbfile = shift @ARGV;

my $site_number;
my $latitude;
my $longitude;
my $tz;

my $geonames_url = "http://api.geonames.org/timezoneJSON?";

my $dbh = DBI->connect( "dbi:SQLite:dbname=$dbfile", "", "", { RaiseError => 1, PrintError => 0 } );

my $sth_upd = $dbh->prepare( "update airports set TIMEZONE_ID=? where SITE_NUMBER=?" );

my $row = 0;

my $sth = $dbh->prepare( "SELECT SITE_NUMBER, REF_LATTITUDE_DEGREES, REF_LONGITUDE_DEGREES,"
            ." TIMEZONE_ID FROM airports" );
$sth->execute;

while ( ( $site_number, $latitude, $longitude, $tz ) = $sth->fetchrow_array )
{
    if ( length( $tz ) > 0 )
    {
        #print "Skipping row=[$row], site=[$site_number], lat=[$latitude], lon=[$longitude]\n";
        #print "timezone=[$tz]\n";
        ++$row;
        next;
    }

    print "Processing row=[$row], site=[$site_number], lat=[$latitude], lon=[$longitude]\n";
    # A service outage can leave a time zone missing. SQLite errors must still fail the build.
    my $json = eval {
        my $body = get $geonames_url."lat=$latitude&lng=$longitude&username=nhasan";
        decode_json( $body );
    };
    if ( ref( $json ) ne "HASH" )
    {
        warn "GeoNames unavailable, stopping online time zone lookup\n";
        last;
    }
    $tz = $json->{timezoneId};
    if ( !length( $tz ) || ref( $tz ) )
    {
        warn "GeoNames returned no time zone for $site_number\n";
        next;
    }

    print "timezone=[$tz]\n";
    $sth_upd->bind_param( 1, $tz );
    $sth_upd->bind_param( 2, $site_number );
    $sth_upd->execute();
    sleep( 1 );
    ++$row;
}

$sth->finish;
$dbh->disconnect();

exit;

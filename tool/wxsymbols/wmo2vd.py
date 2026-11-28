#!/usr/bin/env python3

#/*
# * FlightIntel
# *
# * Copyright 2026 Nadeem Hasan <nhasan@nadmm.com>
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

# Builds the app's weather symbol drawables from the WMO international weather
# symbols.
#
# Usage: wmo2vd.py [svg_dir] [output_dir]
#
# svg_dir caches the WMO symbol SVGs; any that are missing are downloaded into
# it. It defaults to a wmo_svg directory next to this script. output_dir
# defaults to the app's src/main/res/drawable.
#
# Needs the svgelements package: pip install svgelements
#
# The symbols come from the OGC Meteorology and Oceanography Domain Working
# Group's WorldWeatherSymbols set (CC BY 4.0), which the About screen credits:
# https://github.com/OGCMetOceanDWG/WorldWeatherSymbols
#
# Android vector drawables only take paths, so each symbol's shapes, <use>
# references and transforms are flattened into plain paths. Each symbol is then
# scaled to fill the 24dp icon, as the app's earlier symbols did, and tinted
# by the app with the flight category colour. MAPPING says which WMO symbol
# each drawable shows; WxSymbol.kt maps the METAR codes to the drawables.

import io
import os
import re
import sys
import urllib.request

from svgelements import SVG, Shape, Path, Matrix

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, 'wmo_svg')
OUT = sys.argv[2] if len(sys.argv) > 2 else os.path.join(
    HERE, '..', '..', 'src', 'main', 'res', 'drawable')

BASE_URL = ('https://raw.githubusercontent.com/OGCMetOceanDWG/WorldWeatherSymbols/'
            'HEAD/symbols/')

# Drawable -> WMO symbol: ww_NN from code table 4677 (present weather from a
# manned station), wawa_NN from table 4680 (from an automatic station)
MAPPING = {
    'bcfg': 'ww_41',    # BCFG: fog in patches
    'bldu': 'ww_07',    # BLDU: dust or sand raised by wind
    'blsa': 'ww_07',    # BLSA
    'blsn': 'ww_38',    # BLSN: blowing snow, generally high
    'br': 'ww_10',      # BR: mist
    'drsn': 'ww_36',    # DRSN: drifting snow, generally low
    'du': 'ww_06',      # DU: widespread dust in suspension
    'dz': 'ww_53',      # DZ: drizzle, moderate
    'fc': 'ww_19',      # FC, +FC: funnel cloud, tornado
    'fg': 'ww_45',      # FG: fog, sky invisible
    'fu': 'ww_04',      # FU, VA: visibility reduced by smoke or volcanic ash
    'fzdz': 'ww_57',    # FZDZ, +FZDZ: freezing drizzle, moderate or heavy
    'fzfg': 'ww_49',    # FZFG: fog depositing rime
    'fzra': 'ww_67',    # FZRA, +FZRA: freezing rain, moderate or heavy
    'gr': 'ww_90',      # GR, SHGR: hail showers, moderate or heavy
    'gs': 'ww_88',      # GS, SHGS: small hail showers, moderate or heavy
    'h_dz': 'ww_55',    # +DZ: drizzle, heavy
    'h_ra': 'ww_65',    # +RA: rain, heavy
    'h_shra': 'ww_81',  # +SHRA: rain showers, moderate or heavy
    'h_shsn': 'ww_86',  # +SHSN: snow showers, moderate or heavy
    'h_sn': 'ww_75',    # +SN: snow, heavy
    'h_ss': 'ww_34',    # +DS, +SS: severe duststorm or sandstorm
    'h_tsgr': 'ww_99',  # +TSGR: heavy thunderstorm with hail
    'h_tsgs': 'ww_99',  # +TSGS: WMO's hail includes small hail
    'h_tsra': 'ww_97',  # +TSRA, +TSSN, +TSPL: heavy thunderstorm with rain or snow
    'hz': 'ww_05',      # HZ: haze
    'ic': 'ww_76',      # IC: diamond dust (ice crystals)
    'l_dz': 'ww_51',    # -DZ: drizzle, slight
    'l_fzdz': 'ww_56',  # -FZDZ: freezing drizzle, slight
    'l_fzra': 'ww_66',  # -FZRA: freezing rain, slight
    'l_gr': 'ww_89',    # -GR, -SHGR: hail showers, slight
    'l_gs': 'ww_87',    # -GS, -SHGS: small hail showers, slight
    'l_ra': 'ww_61',    # -RA: rain, slight
    'l_sh': 'ww_80',    # -SH, -SHRA: rain showers, slight
    'l_shsn': 'ww_85',  # -SHSN: snow showers, slight
    'l_sn': 'ww_71',    # -SN: snow, slight
    'mifg': 'ww_12',    # MIFG: shallow fog
    'pl': 'ww_79',      # PL, SHPL: ice pellets
    'po': 'ww_08',      # PO: dust or sand whirls
    'prfg': 'ww_44',    # PRFG: fog, sky visible
    'ra': 'ww_63',      # RA: rain, moderate
    'sa': 'ww_06',      # SA, BLPY: sand in suspension
    'sg': 'ww_77',      # SG: snow grains
    'sh': 'ww_81',      # SH, +SH: showers, moderate or heavy
    'shra': 'ww_81',    # SHRA: rain showers, moderate or heavy
    'shsn': 'ww_86',    # SHSN: snow showers, moderate or heavy
    'sn': 'ww_73',      # SN: snow, moderate
    'sq': 'ww_18',      # SQ: squalls
    'ss': 'ww_31',      # DS, SS, DRDU, DRSA: duststorm or sandstorm
    'ts': 'ww_17',      # TS: thunderstorm, no precipitation
    'tsgr': 'ww_96',    # TSGR, TSGS: thunderstorm with hail
    'tsra': 'ww_95',    # TSRA, TSSN, TSPL: thunderstorm with rain or snow
    'up': 'wawa_40',    # UP: precipitation, reported by an automatic station
    'vcbr': 'vcbr',     # VCBR: no WMO code, see VCBR_SVG
    'vcfg': 'ww_40',    # VCFG: fog at a distance
    'vcsh': 'ww_16',    # VCSH: precipitation within sight
    'vcss': 'ww_09',    # VCDS, VCSS: duststorm or sandstorm within sight
    'vcts': 'ww_13',    # VCTS: lightning visible, no thunder heard
}

# ww 07 also carries the ships' blowing spray symbol after a slash; keep only
# the land symbol ($)
EXCLUDE = {'ww_07': {'path5800', 'path3001'}}

# No WMO code for mist in the vicinity: ww 10's mist lines in ww 40's brackets,
# the brackets WMO uses for "at a distance"
VCBR_SVG = '''<svg xmlns="http://www.w3.org/2000/svg" width="55" height="55" viewBox="-27.5 -27.5 55 55">
<path d="m -17.5,-4.5 h 35 m -35,9 h 35 M -15.5,-18.5 a 25,25 0 0 0 0,37 M 15.5,18.5 a 25,25 0 0 0 0,-37"
 style="fill:none;stroke:#000000;stroke-width:3"/></svg>'''

# Space round each symbol, in WMO's 55 x 55 symbol units
PAD = 1.0
# The drawables' viewport size
SIZE = 100.0


def svg_path(name):
    return os.path.join(SRC, name + '.svg')


def fetch(name):
    if name == 'vcbr' or os.path.exists(svg_path(name)):
        return
    table, code = name.split('_')
    folder = {'ww': 'ww_PresentWeather/WeatherSymbol_WMO_PresentWeather_ww_',
              'wawa': 'wawa_PresentWeatherAutomaticStation/'
                      'WeatherSymbol_WMO_PresentWeatherAutomaticStation_wawa_'}[table]
    url = BASE_URL + folder + code + '.svg'
    print('Downloading', url)
    with urllib.request.urlopen(url, timeout=30) as r:
        data = r.read()
    with open(svg_path(name), 'wb') as f:
        f.write(data)


def title_of(name):
    if name == 'vcbr':
        return "Mist in the vicinity, drawn from ww 10's mist lines in ww 40's brackets"
    with open(svg_path(name)) as f:
        m = re.search(r'<svg:title>([^<]*)', f.read())
    t = m.group(1) if m else ''
    t = re.sub(r'^Present weather reported from (a manned|an automatic) weather station: ',
               '', t)
    return t.split(' *')[0].split(' French:')[0].strip()


def load(name):
    if name == 'vcbr':
        return SVG.parse(io.StringIO(VCBR_SVG))
    return SVG.parse(svg_path(name))


def num(v):
    s = ('%.3f' % v).rstrip('0').rstrip('.')
    return '0' if s in ('-0', '') else s


def fmt_d(d):
    return re.sub(r'-?\d+\.?\d*(?:e-?\d+)?', lambda m: num(float(m.group(0))), d)


def shapes(name):
    """The symbol's shapes as (path, filled, stroked, stroke width, cap, join)."""
    out = []
    skip = EXCLUDE.get(name, set())
    for e in load(name).elements():
        if not isinstance(e, Shape) or e.id in skip:
            continue
        filled = e.fill is not None and e.fill.value is not None
        stroked = e.stroke is not None and e.stroke.value is not None
        if not filled and not stroked:
            continue
        sw = e.implicit_stroke_width if stroked else 0
        p = abs(Path(e))          # applies the element's full transform
        if len(p) == 0:
            continue
        cap = e.values.get('stroke-linecap', 'butt')
        join = e.values.get('stroke-linejoin', 'miter')
        out.append((p, filled, stroked, sw, cap, join))
    return out


def bbox(items):
    """Bounds of the shapes, strokes included."""
    xs0, ys0, xs1, ys1 = [], [], [], []
    for p, filled, stroked, sw, cap, join in items:
        x0, y0, x1, y1 = p.bbox()
        h = sw / 2
        xs0.append(x0 - h)
        ys0.append(y0 - h)
        xs1.append(x1 + h)
        ys1.append(y1 + h)
    return min(xs0), min(ys0), max(xs1), max(ys1)


def write(drawable, name, items):
    # Scale the symbol to fill the viewport, centred
    x0, y0, x1, y1 = bbox(items)
    side = max(x1 - x0, y1 - y0) + 2 * PAD
    left, top = (x0 + x1 - side) / 2, (y0 + y1 - side) / 2
    k = SIZE / side
    m = Matrix('translate(%f,%f) scale(%f)' % (-left * k, -top * k, k))
    paths = []
    for p, filled, stroked, sw, cap, join in items:
        attrs = ['android:pathData="%s"' % fmt_d((p * m).d()),
                 'android:fillColor="%s"' % ('#FF000000' if filled else '#00000000')]
        if stroked:
            attrs += ['android:strokeColor="#FF000000"',
                      'android:strokeWidth="%s"' % num(sw * k)]
            if cap != 'butt':
                attrs.append('android:strokeLineCap="%s"' % cap)
            if join != 'miter':
                attrs.append('android:strokeLineJoin="%s"' % join)
        paths.append('    <path\n        ' + '\n        '.join(attrs) + ' />')
    code = 'composite' if name == 'vcbr' else name.replace('_', ' ')
    text = ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<!-- WMO present weather symbol %s: %s.\n'
            '     From WorldWeatherSymbols, (C) OGC Meteorology and Oceanography Domain\n'
            '     Working Group, CC BY 4.0: https://github.com/OGCMetOceanDWG/WorldWeatherSymbols -->\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="24dp"\n'
            '    android:height="24dp"\n'
            '    android:viewportWidth="%s"\n'
            '    android:viewportHeight="%s">\n'
            '%s\n'
            '</vector>\n'
            % (code, title_of(name), num(SIZE), num(SIZE), '\n'.join(paths)))
    with open(os.path.join(OUT, drawable + '.xml'), 'w') as f:
        f.write(text)


def main():
    os.makedirs(SRC, exist_ok=True)
    os.makedirs(OUT, exist_ok=True)
    for name in sorted(set(MAPPING.values())):
        fetch(name)
    for drawable, name in sorted(MAPPING.items()):
        write(drawable, name, shapes(name))
    print(len(MAPPING), 'drawables written to', os.path.normpath(OUT))


if __name__ == '__main__':
    main()

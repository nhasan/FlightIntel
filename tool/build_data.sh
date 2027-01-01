#!/bin/bash

#/*
# * FlightIntel for Pilots
# *
# * Copyright 2019-2026 Nadeem Hasan <nhasan@nadmm.com>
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

# Builds and checks the FlightIntel data files for a data cycle, and publishes
# them to Google Storage when asked to. data_cycle.py works out the FAA's names
# for the cycle, check_data.py checks the databases and publish_data.py uploads
# them and the manifest.
#
# The data sets (FADDS, d-TPP, d-CS, DOF, library) are independent, so they
# are built in parallel. Each one logs to data/logs/<cycle>/<name>.log. A data
# set is skipped if its .db.gz was built with the same loaders. If any build
# or check fails, nothing is published.
#
# Ubuntu package dependencies:
#   sudo apt install curl unzip libdbi-perl libdbd-sqlite3-perl libtext-autoformat-perl \
#       libtext-csv-perl libjson-perl libxml-twig-perl libwww-perl
#   sudo apt install pigz      # optional, faster compression
#   sudo apt install python3
#
# Install Google Cloud CLI: https://docs.cloud.google.com/sdk/docs/install-sdk#deb

set -uo pipefail

cd "$(dirname "$(readlink -f "$0")")" || exit 1

usage() {
    cat <<EOF
Usage: $(basename "$0") [options]

Builds and checks the data files for a cycle. Nothing is published without
--publish, which shows the changes and asks first.

  -c, --cycle CYCLE     next (default), current or the start date as YYMMDD
  -r, --refresh NAME    Download NAME's source again and rebuild it (fadds,
                        dtpp, dcs or dof). Can be repeated
  -a, --accept-changes  Accept all differences flagged on this run after review
  -f, --format FORMAT   Airport builds use csv. Use txt only to make a local
                        comparison from a downloaded subscription
      --preview         Build locally and show the publication plan without
                        changing the bucket. Cannot be used with --publish
  -p, --publish         Publish the cycle once it is built and checked
  -s, --serial          Build one data set at a time, with full output on the
                        console
  -h, --help            Show this help

Data defaults to the data directory beside this script (tool/data).
Set FLIGHTINTEL_DATA only to use a different directory.
See tool/PUBLISHING.md for setup, a read-only preview and the publishing steps.
EOF
}

SERIAL=0
PREVIEW=0
PUBLISH=0
CYCLE=next
FORMAT=csv
CHECK_ARGS=()
declare -A REFRESH=()
while (( $# )); do
    case $1 in
        -s|--serial)  SERIAL=1 ;;
        --preview)    PREVIEW=1 ;;
        -p|--publish) PUBLISH=1 ;;
        -a|--accept-changes) CHECK_ARGS+=(--accept-changes) ;;
        -c|--cycle)
            [[ -n ${2:-} ]] || { usage >&2; exit 2; }
            CYCLE=$2; shift ;;
        -f|--format)
            case ${2:-} in
                csv|txt) FORMAT=$2; shift ;;
                *) usage >&2; exit 2 ;;
            esac ;;
        -r|--refresh)
            case ${2:-} in
                fadds|dtpp|dcs|dof) REFRESH[$2]=1; shift ;;
                *) usage >&2; exit 2 ;;
            esac ;;
        -h|--help)    usage; exit 0 ;;
        *)            usage >&2; exit 2 ;;
    esac
    shift
done
if (( PREVIEW && PUBLISH )); then
    echo "Choose either --preview or --publish." >&2
    exit 2
fi

# ---------------------------------------------------------------------------
# Console output
# ---------------------------------------------------------------------------

if [[ -t 1 ]]; then
    TTY=1
    C_HEAD=$(tput bold; tput setaf 39)
    C_ERR=$(tput bold; tput setaf 125)
    C_OK=$(tput setaf 2)
    C_DIM=$(tput setaf 245)
    C_OFF=$(tput sgr0)
else
    TTY=0
    C_HEAD='' C_ERR='' C_OK='' C_DIM='' C_OFF=''
fi

heading() { printf '\n%s%s%s\n' "$C_HEAD" "$*" "$C_OFF"; }
error()   { printf '%s%s%s\n' "$C_ERR" "$*" "$C_OFF" >&2; }

# Formats a number of seconds as 1h02m03s, 2m03s or 3s.
fmt_time() {
    local s=$1
    if (( s >= 3600 )); then
        printf '%dh%02dm%02ds' $((s / 3600)) $((s % 3600 / 60)) $((s % 60))
    elif (( s >= 60 )); then
        printf '%dm%02ds' $((s / 60)) $((s % 60))
    else
        printf '%ds' "$s"
    fi
}

# ---------------------------------------------------------------------------
# Configuration
# ---------------------------------------------------------------------------

NAMES=$(./data_cycle.py "${CYCLE}") || exit 2
eval "${NAMES}"

DATA_DIR=${FLIGHTINTEL_DATA:-data}
OUT_DIR=${DATA_DIR}/database
LIBRARY_DIR=${DATA_DIR}/library
LIBRARY_CONFIG=library_data.csv
LOG_DIR=${DATA_DIR}/logs/${DATA_CYCLE}
STAMP_DIR=${DATA_DIR}/stamps
SUBSCRIPTION=28DaySubscription_Effective_${FADDS_CYCLE}.zip
FADDS_DIR=${DATA_DIR}/FADDS/${DATA_CYCLE}

# Keep legacy comparisons away from the archives read by publish_data.py,
# the time zone cache and the build stamps. Use the same source as the CSV build.
if [[ ${FORMAT} == txt ]]; then
    if (( PREVIEW || PUBLISH || ${#REFRESH[@]} || ${#CHECK_ARGS[@]} )); then
        error "Text is for local comparisons only. Omit --format txt to build, preview or publish from CSV."
        exit 2
    fi
    set -e
    src=${DATA_DIR}/comparison/${DATA_CYCLE}
    mkdir -p "${src}"
    if ! unzip -o -q -d "${src}" "${FADDS_DIR}/${SUBSCRIPTION}" \
            {APT,TWR,AWOS,NAV,ILS,AFF,WXL,COM}.txt Layout_Data/{apt,Twr,awos,nav,ils,aff,Wxl,com}_rf.txt; then
        error "Legacy comparison requires a downloaded subscription with all text files and layouts."
        exit 1
    fi
    ./check_data.py --layouts "${src}"
    db=${DATA_DIR}/comparison/fadds_${DATA_CYCLE}.db
    part=$(mktemp "${db}.XXXXXXXX")
    trap 'rm -f -- "${part}" "${part}-journal"' EXIT
    ./load_fadds.pl "${src}" "${part}"
    mv -f -- "${part}" "${db}"
    echo "Text database for local comparison: ${db}"
    exit 0
fi

if command -v pigz > /dev/null; then
    GZIP_CMD=pigz
else
    GZIP_CMD=gzip
fi

mkdir -p "${OUT_DIR}" "${LIBRARY_DIR}" "${LOG_DIR}" "${STAMP_DIR}"

heading "FlightIntel data build"
printf '  %-12s %s\n' \
    "DATA_CYCLE"  "${DATA_CYCLE}" \
    "FADDS_CYCLE" "${FADDS_CYCLE}" \
    "FADDS_FORMAT" "${FORMAT}" \
    "DTPP_CYCLE"  "${DTPP_CYCLE}" \
    "DCS_CYCLE"   "${DCS_CYCLE}"
printf '  %s%-12s %s%s\n' "${C_DIM}" "Logs" "${LOG_DIR}/" "${C_OFF}"

# ---------------------------------------------------------------------------
# Job helpers. These run inside a job subshell with `set -e`, so any failing
# command fails the job. $JOB is the name of the running job.
# ---------------------------------------------------------------------------

# step LABEL [DETAIL]: shows LABEL on the status line and logs a step header.
step() {
    printf '%s\n' "$1" > "${LOG_DIR}/${JOB}.step"
    printf '\n==> [%(%T)T] %s\n' -1 "${2:-$1}"
}

# run CMD [ARGS...]: runs a build step.
run() {
    step "$(basename "$1")" "$*"
    "$@"
}

# download URL DEST: downloads URL unless DEST already exists or the job is
# being refreshed. Downloads go to a .part file first, so a failed download is
# never mistaken for a good one.
download() {
    local url=$1 dest=$2
    if [[ -s ${dest} && -z ${REFRESH[${JOB}]:-} ]]; then
        echo "Using downloaded ${dest}"
        return 0
    fi
    step "downloading $(basename "${dest}")" "Downloading ${url}"
    mkdir -p "$(dirname "${dest}")"
    local progress=(--silent --show-error)
    (( SERIAL && TTY )) && progress=(--progress-bar)
    curl --fail --location --retry 3 --retry-delay 10 "${progress[@]}" \
        --output "${dest}.part" "${url}"
    # Invalidate before the rename, even when both downloads have the same mtime.
    rm -f -- "${dest%/*}/.extracted-${dest##*/}"
    mv -f -- "${dest}.part" "${dest}"
}

# extract ZIP DIR: unzips ZIP into DIR unless that already completed.
extract() {
    local zip=$1 dir=$2
    local marker
    marker="${dir}/.extracted-$(basename "${zip}")"
    [[ -f ${marker} && ! ${zip} -nt ${marker} ]] && return 0
    step "extracting $(basename "${zip}")" "Extracting ${zip}"
    unzip -o -q -d "${dir}" "${zip}"
    touch "${marker}"
}

# begin_db DB: starts a fresh database. Until end_db, a failed or interrupted
# job deletes DB so a partial database is never compressed or synced.
begin_db() {
    DB=$1
    rm -f -- "${DB}" "${DB}-journal"
    trap 'rm -f -- "${DB}" "${DB}-journal" "${DB}.gz.part"' EXIT
}

# end_db: compresses the finished database.
end_db() {
    step "compressing" "Compressing ${DB}"
    "${GZIP_CMD}" -c -- "${DB}" > "${DB}.gz.part"
    mv -f -- "${DB}.gz.part" "${DB}.gz"
    rm -f -- "${DB}"
    trap - EXIT
    ls -l "${DB}.gz"
}

out_file() { printf '%s/%s_%s.db' "${OUT_DIR}" "$1" "${DATA_CYCLE}"; }

stamp_file() { printf '%s/%s_%s' "${STAMP_DIR}" "$1" "${DATA_CYCLE}"; }

# fingerprint NAME: identifies the loaders that data set NAME is built with.
fingerprint() {
    local -a files
    case $1 in
        fadds)   files=(load_nasr.py nasr_aixm.py data_cycle.py nasr_schema.sql load_wx_stations.pl
                        load_atc_phones.pl atc_phones.csv cached_tz_lookup.pl geonames_tz_lookup.pl) ;;
        dtpp)    files=(load_dtpp_metadata.pl) ;;
        dcs)     files=(load_dafd_metadata.pl) ;;
        dof)     files=(load_dof.pl) ;;
        library) files=(load_library.pl "${LIBRARY_CONFIG}") ;;
    esac
    cat -- "${files[@]}" | sha256sum | cut -d ' ' -f 1
}

# ---------------------------------------------------------------------------
# Jobs
# ---------------------------------------------------------------------------

job_fadds() {
    local prev=${OUT_DIR}/fadds_prev.db
    local source=${FADDS_DIR}/${SUBSCRIPTION}
    download "https://nfdc.faa.gov/webContent/28DaySub/${SUBSCRIPTION}" "${source}"
    begin_db "$(out_file fadds)"
    run ./load_nasr.py "${source}" "${DB}"
    run ./load_wx_stations.pl "${FADDS_DIR}" "${DB}"
    run ./load_atc_phones.pl "${DB}"
    run ./cached_tz_lookup.pl "${DB}" "${prev}"
    # The loader tolerates lookup outages but propagates database failures.
    run ./geonames_tz_lookup.pl "${DB}"
    step "saving fadds_prev.db" "Copying ${DB} to ${prev}"
    cp -f -- "${DB}" "${prev}"
    end_db
}

job_dtpp() {
    local src=${DATA_DIR}/d-TPP/${DTPP_CYCLE}
    download "https://aeronav.faa.gov/d-tpp/${DTPP_CYCLE}/xml_data/d-TPP_Metafile.xml" \
        "${src}/d-TPP_Metafile.xml"
    begin_db "$(out_file dtpp)"
    run ./load_dtpp_metadata.pl "${src}" "${DB}"
    end_db
}

job_dcs() {
    local src=${DATA_DIR}/d-CS/${DCS_CYCLE}
    local name=afd_${DCS_CYCLE}.xml
    download "https://aeronav.faa.gov/afd/${DCS_CYCLE}/${name}" "${src}/${name}"
    begin_db "$(out_file dcs)"
    run ./load_dafd_metadata.pl "${DCS_CYCLE}" "${src}" "${DB}"
    end_db
}

job_dof() {
    local src=${DATA_DIR}/DOF/${DATA_CYCLE}
    local name=DAILY_DOF_DAT.ZIP
    download "https://aeronav.faa.gov/Obst_Data/${name}" "${src}/${name}"
    extract "${src}/${name}" "${src}"
    begin_db "$(out_file dof)"
    run ./load_dof.pl "${src}" "${DB}"
    end_db
}

job_library() {
    local -a pdfs
    mapfile -d '' pdfs < <(find "${LIBRARY_DIR}" -name '*.pdf' -print0)
    if (( ${#pdfs[@]} )); then
        step "compressing ${#pdfs[@]} PDFs" "Compressing ${#pdfs[@]} library PDFs"
        printf '%s\0' "${pdfs[@]}" | xargs -0 -n 1 -P "$(nproc)" "${GZIP_CMD}" -f -v --
    fi
    # load_library.pl records the size of each .pdf.gz, so it runs after
    # the PDFs are compressed.
    begin_db "$(out_file library)"
    run ./load_library.pl "${LIBRARY_DIR}" "${DB}"
    end_db
}

# Runs job NAME in the current (sub)shell.
job_main() {
    set -e -o pipefail
    trap 'exit 130' INT TERM
    JOB=$1
    local stamp stamp_path
    stamp_path=$(stamp_file "${JOB}")
    # A refresh can replace the source before a loader fails or is interrupted.
    # Keep the last complete archive, but never reuse it as a successful refresh.
    rm -f -- "${stamp_path}"
    stamp=$(fingerprint "${JOB}")
    printf '%s: started %(%F %T)T\n' "${JOB}" -1
    "job_$1"
    printf '%s\n' "${stamp}" > "${stamp_path}"
    printf '\n%s: finished %(%F %T)T\n' "${JOB}" -1
}

# ---------------------------------------------------------------------------
# Job runner
# ---------------------------------------------------------------------------

declare -A PID START
RUNNING=()
FAILED=()

# A file descriptor that never has input, so `read -t` can sleep without
# starting an external process.
exec {SLEEP_FD}<> <(:)
nap() { read -r -t "$1" -u "${SLEEP_FD}" || true; }

# read_step NAME: prints the current step of job NAME.
read_step() { cat -- "${LOG_DIR}/$1.step" 2> /dev/null || echo "starting"; }

# start_step NAME: resets the step of job NAME before it starts, so the status
# line never reads a missing or stale step file.
start_step() { echo "starting" > "${LOG_DIR}/$1.step"; }

clear_status() { if (( TTY && !SERIAL )); then printf '\r\e[K'; fi; }

# report NAME RC: prints the result of a finished job.
report() {
    local name=$1 rc=$2 log=${LOG_DIR}/$1.log
    local elapsed
    elapsed=$(fmt_time $((SECONDS - START[$1])))
    clear_status
    if (( rc == 0 )); then
        printf '  %s✔%s %-14s %-44s %s%s%s\n' "${C_OK}" "${C_OFF}" "${name}" \
            "done" "${C_DIM}" "${elapsed}" "${C_OFF}"
    else
        FAILED+=("${name}")
        local where
        where=$(read_step "${name}")
        printf '  %s✘ %-14s %-44s %s%s\n' "${C_ERR}" "${name}" \
            "failed: ${where}" "${elapsed}" "${C_OFF}"
        if (( !SERIAL )); then
            printf '%s' "${C_DIM}"
            tr '\r' '\n' < "${log}" | grep -v '^[[:space:]]*$' | tail -n 15 | sed 's/^/      │ /'
            printf '      └ full log: %s%s\n' "${log}" "${C_OFF}"
        fi
    fi
}

# skip NAME REASON: reports a job that does not need to run.
skip() {
    printf '  %s• %-14s %s%s\n' "${C_DIM}" "$1" "$2" "${C_OFF}"
}

# Draws the status line: a spinner, then each running job's current step.
draw_status() {
    local frames='⠋⠙⠹⠸⠼⠴⠦⠧⠇⠏' name line='' sep=''
    for name in "${RUNNING[@]}"; do
        line+="${sep}${name}: $(read_step "${name}") $(fmt_time $((SECONDS - START[${name}])))"
        sep='  │  '
    done
    line="${frames:$((TICK % 10)):1} ${line}"
    printf '\r\e[K%s%s%s' "${C_DIM}" "${line:0:$((COLS - 1))}" "${C_OFF}"
}

on_interrupt() {
    clear_status
    error "Interrupted, stopping jobs..."
    local name
    for name in "${RUNNING[@]}"; do
        kill -TERM -- "-${PID[${name}]}" 2> /dev/null
    done
    wait
    exit 130
}

# run_jobs NAME...: runs the jobs, in parallel unless --serial was given.
run_jobs() {
    local name rc
    if (( SERIAL )); then
        for name in "$@"; do
            printf '\n%s── %s %s%s\n' "${C_HEAD}" "${name}" \
                "──────────────────────────────────────────" "${C_OFF}"
            START[${name}]=${SECONDS}
            start_step "${name}"
            ( job_main "${name}" ) < /dev/null 2>&1 | tee "${LOG_DIR}/${name}.log"
            rc=${PIPESTATUS[0]}
            (( rc == 130 )) && exit 130
            report "${name}" "${rc}"
        done
        return 0
    fi

    # Job control puts each job in its own process group, so an interrupt can
    # stop a job together with the loader it is running.
    set -m
    trap on_interrupt INT TERM
    for name in "$@"; do
        START[${name}]=${SECONDS}
        start_step "${name}"
        ( job_main "${name}" ) < /dev/null > "${LOG_DIR}/${name}.log" 2>&1 &
        PID[${name}]=$!
        RUNNING+=("${name}")
        (( TTY )) || printf '  - %-14s started\n' "${name}"
    done

    TICK=0
    while (( ${#RUNNING[@]} )); do
        local still=()
        for name in "${RUNNING[@]}"; do
            if kill -0 "${PID[${name}]}" 2> /dev/null; then
                still+=("${name}")
            else
                wait "${PID[${name}]}"
                rc=$?
                report "${name}" "${rc}"
            fi
        done
        RUNNING=("${still[@]}")
        if (( ${#RUNNING[@]} )); then
            (( TTY )) && draw_status
            nap 0.25
            (( ++TICK ))
        fi
    done
    trap - INT TERM
    set +m
    return 0
}

COLS=$(tput cols 2> /dev/null || echo 80)
trap 'COLS=$(tput cols 2> /dev/null || echo 80)' WINCH

# ---------------------------------------------------------------------------
# Build
# ---------------------------------------------------------------------------

heading "Building data files"

BUILD=()
for name in fadds dtpp dcs dof library; do
    db=$(out_file "${name}").gz
    if [[ ! -f ${db} || -n ${REFRESH[${name}]:-} ]]; then
        BUILD+=("${name}")
    elif [[ $(cat -- "$(stamp_file "${name}")" 2> /dev/null) != "$(fingerprint "${name}")" ]]; then
        printf '  • %-14s %s\n' "${name}" "rebuilding, its loader or configuration changed"
        BUILD+=("${name}")
    elif [[ ${name} == library && -n $(find "${LIBRARY_DIR}" -name '*.pdf' -print -quit) ]]; then
        # The library database lists each PDF with its compressed size.
        BUILD+=(library)
    else
        skip "${name}" "up to date: ${db}"
    fi
done

BUILD_START=${SECONDS}
if (( ${#BUILD[@]} )); then
    run_jobs "${BUILD[@]}"
fi

if (( ${#FAILED[@]} )); then
    heading "Build failed"
    error "Failed: ${FAILED[*]}. Nothing was published."
    exit 1
fi

# ---------------------------------------------------------------------------
# Check and publish
# ---------------------------------------------------------------------------

# Pin the resolved date and keep any one-command data directory override.
show_command() {
    printf '  '
    if [[ -n ${FLIGHTINTEL_DATA:-} ]]; then
        printf 'FLIGHTINTEL_DATA=%q ' "${DATA_DIR}"
    fi
    printf './tool/build_data.sh --cycle %s %s\n' "${DATA_CYCLE}" "$*"
}

heading "Checking cycle ${DATA_CYCLE}"
args=("${DATA_CYCLE}" --data "${DATA_DIR}" "${CHECK_ARGS[@]}")
if (( PREVIEW )); then
    ./publish_data.py "${args[@]}" --dry-run || exit $?
    echo "Preview only. Nothing was published."
    echo "After approval, publish cycle ${DATA_CYCLE} from the repository root."
    show_command --publish
    if (( ${#CHECK_ARGS[@]} )); then
        echo "Append --accept-changes only if the same reviewed warnings remain."
    fi
    exit 0
fi
if (( PUBLISH )); then
    # The publisher checks a private copy and uploads that same copy.
    exec ./publish_data.py "${args[@]}"
fi
if ! ./check_data.py "${args[@]}"; then
    error "Nothing was published."
    exit 1
fi
heading "Built and checked in $(fmt_time $((SECONDS - BUILD_START)))"

echo "Nothing was published. When ready, preview cycle ${DATA_CYCLE} from the repository root."
show_command --refresh dof --preview

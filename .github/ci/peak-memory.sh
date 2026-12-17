#!/usr/bin/env bash
# Report the runner's memory high-water mark around a CI job.
# memory.peak belongs to the runner service cgroup and is a high-water mark since that service
# started, not a per-job value: compare the "start" and "end" readings. It includes reclaimable
# page cache; "anon" from memory.stat is the part the OOM killer counts.
# "start" also launches a detached sampler that reads memory.current every 5 s; "end" reports the
# highest sample as this job's peak. Samples and the sampler PID live under ${RUNNER_TEMP:-/tmp}.

label="${1:-memory}"
echo "--- memory: $label ---"

# The budget assumes maxParallelForks == 1, which KotlinSetup derives from availableProcessors().
echo "nproc: $(nproc 2>/dev/null || echo unavailable)"

cg=""
v2="$(sed -n 's/^0:://p' /proc/self/cgroup | head -n 1)"
if [ -n "$v2" ] && [ -r "/sys/fs/cgroup${v2}/memory.peak" ]; then
  cg="/sys/fs/cgroup${v2}"
else
  v1="$(sed -n 's/^[^:]*:memory://p' /proc/self/cgroup | head -n 1)"
  if [ -n "$v1" ] && [ -r "/sys/fs/cgroup/memory${v1}/memory.max_usage_in_bytes" ]; then
    cg="/sys/fs/cgroup/memory${v1}"
  fi
fi

# Sampler state is per job: the runner gives each job its own RUNNER_TEMP. The optional override
# lets the script be exercised with a synthetic cgroup outside CI.
sample_cg="${PEAK_MEMORY_CGROUP:-$cg}"
run_dir="${RUNNER_TEMP:-/tmp}"
samples_file="$run_dir/peak-memory.samples"
pid_file="$run_dir/peak-memory.pid"

sample_memory() {
  local current="" anon=""
  if [ -n "$sample_cg" ]; then
    if [ -r "$sample_cg/memory.current" ]; then
      current="$(cat "$sample_cg/memory.current")"
    elif [ -r "$sample_cg/memory.usage_in_bytes" ]; then
      current="$(cat "$sample_cg/memory.usage_in_bytes")"
    fi
    if [ -r "$sample_cg/memory.stat" ]; then
      anon="$(awk '$1 == "anon" { print $2; exit }' "$sample_cg/memory.stat")"
    fi
  fi
  [ -n "$current" ] || return 0
  printf '%s %s\n' "$current" "${anon:-0}" >> "$samples_file"
}

if [ -n "$cg" ]; then
  echo "cgroup: $cg"
  if [ -r "$cg/memory.peak" ]; then
    echo "memory.peak: $(cat "$cg/memory.peak") bytes"
  elif [ -r "$cg/memory.max_usage_in_bytes" ]; then
    echo "memory.max_usage_in_bytes: $(cat "$cg/memory.max_usage_in_bytes") bytes"
  fi
  if [ -r "$cg/memory.stat" ]; then
    grep -E '^(anon|file|slab) ' "$cg/memory.stat" || true
  fi
else
  free -m
fi

case "$label" in
  start)
    : > "$samples_file"
    (
      while :; do
        sample_memory
        sleep 5
      done
    ) </dev/null >/dev/null 2>&1 &
    echo $! > "$pid_file"
    echo "job sampler: pid $(cat "$pid_file"), interval 5 s"
    ;;
  end)
    if [ -f "$pid_file" ]; then
      kill "$(cat "$pid_file")" 2>/dev/null || true
      rm -f "$pid_file"
    fi
    if [ -s "$samples_file" ]; then
      stats="$(awk 'NR == 1 { m = $1 + 0; a = $2 + 0 } $1 + 0 > m { m = $1 + 0 } $2 + 0 > a { a = $2 + 0 } END { print m + 0, a + 0, NR }' "$samples_file")"
      set -- $stats
      echo "job.memory.peak: $1 bytes (samples: $3)"
      echo "job.anon.peak: $2 bytes"
    else
      echo "no samples"
    fi
    rm -f "$samples_file"
    ;;
esac

exit 0

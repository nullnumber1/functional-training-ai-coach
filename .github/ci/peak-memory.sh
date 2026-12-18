#!/usr/bin/env bash
# Report the runner's memory high-water mark around a CI job.
# memory.peak belongs to the runner service cgroup and is a high-water mark since that service
# started, not a per-job value: compare the "start" and "end" readings. It includes reclaimable
# page cache; "anon" from memory.stat is the part the OOM killer counts.
# "start" also launches a detached sampler that reads memory.current and the top RSS processes
# every 5 s; "end" reports the highest samples as this job's peak. Samples and the sampler PID live
# under ${RUNNER_TEMP:-/tmp}.

label="${1:-memory}"
echo "--- memory: $label ---"

# The budget assumes maxParallelForks == 1, which KotlinSetup derives from availableProcessors().
echo "nproc: $(nproc 2>/dev/null || echo unavailable)"

cg=""
if [ -r /proc/self/cgroup ]; then
  v2="$(sed -n 's/^0:://p' /proc/self/cgroup | head -n 1)"
  if [ -n "$v2" ] && [ -r "/sys/fs/cgroup${v2}/memory.peak" ]; then
    cg="/sys/fs/cgroup${v2}"
  else
    v1="$(sed -n 's/^[^:]*:memory://p' /proc/self/cgroup | head -n 1)"
    if [ -n "$v1" ] && [ -r "/sys/fs/cgroup/memory${v1}/memory.max_usage_in_bytes" ]; then
      cg="/sys/fs/cgroup/memory${v1}"
    fi
  fi
fi

# Sampler state is per job: the runner gives each job its own RUNNER_TEMP. The optional override
# lets the script be exercised with a synthetic cgroup outside CI.
sample_cg="${PEAK_MEMORY_CGROUP:-$cg}"
run_dir="${RUNNER_TEMP:-/tmp}"
samples_file="$run_dir/peak-memory.samples"
procs_file="$run_dir/peak-memory.procs"
pid_file="$run_dir/peak-memory.pid"
peak_file="$run_dir/peak-memory.peak"

# Linux has free; macOS does not.
print_free() {
  command -v free >/dev/null 2>&1 && free -m
}

read_memory_peak() {
  if [ -n "$sample_cg" ]; then
    if [ -r "$sample_cg/memory.peak" ]; then
      cat "$sample_cg/memory.peak"
    elif [ -r "$sample_cg/memory.max_usage_in_bytes" ]; then
      cat "$sample_cg/memory.max_usage_in_bytes"
    fi
  fi
}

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

# Top RSS processes of this tick: a JVM that grows between samples still shows up in the per-kind
# peak reported at the end.
sample_processes() {
  ps -eo rss=,args= 2>/dev/null | sort -nr | head -n 8 >> "$procs_file" || true
}

# The limits as configured for this job, plus the ones actually applied by running daemons.
print_jvm_limits() {
  echo "jvm limits:"
  if [ -f gradle.properties ]; then
    echo "gradle.properties:"
    grep -E '^(org\.gradle\.(jvmargs|workers\.max)|kotlin\.daemon\.jvmargs)=' gradle.properties || true
  fi
  if [ -n "${GRADLE_OPTS:-}" ]; then
    echo "GRADLE_OPTS: $GRADLE_OPTS"
  fi
  echo "running daemons:"
  ps -eo args= 2>/dev/null |
    grep -E 'GradleDaemon|KotlinCompileDaemon' |
    grep -v grep |
    while IFS= read -r line; do
      echo "running: $(printf '%s\n' "$line" | grep -oE -- '-Xmx[^ ]+|-XX:MaxMetaspaceSize=[^ ]+' | tr '\n' ' ')"
    done
}

if [ -n "$cg" ]; then
  echo "cgroup: $cg"
  [ -r "$cg/memory.max" ] && echo "memory.max: $(cat "$cg/memory.max") bytes"
  if [ -r "$cg/memory.peak" ]; then
    echo "memory.peak: $(cat "$cg/memory.peak") bytes"
  elif [ -r "$cg/memory.max_usage_in_bytes" ]; then
    echo "memory.max_usage_in_bytes: $(cat "$cg/memory.max_usage_in_bytes") bytes"
  fi
  [ -r "$cg/memory.swap.current" ] && echo "memory.swap.current: $(cat "$cg/memory.swap.current") bytes"
  [ -r "$cg/memory.swap.max" ] && echo "memory.swap.max: $(cat "$cg/memory.swap.max") bytes"
  [ -r "$cg/memory.events" ] && grep -E '^(oom|oom_kill|high|max) ' "$cg/memory.events" || true
  if [ -r "$cg/memory.stat" ]; then
    grep -E '^(anon|file|slab) ' "$cg/memory.stat" || true
  fi
else
  print_free
fi
print_jvm_limits

case "$label" in
  start)
    print_free
    : > "$samples_file"
    : > "$procs_file"
    read_memory_peak > "$peak_file" || true
    (
      while :; do
        sample_memory
        sample_processes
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
    if [ -s "$procs_file" ]; then
      echo "process peaks:"
      awk '
        {
          rss = $1 + 0
          $1 = ""
          sub(/^ +/, "", $0)
          kind = "other"
          if ($0 ~ /GradleDaemon/) kind = "gradle-daemon"
          else if ($0 ~ /KotlinCompileDaemon/) kind = "kotlin-daemon"
          else if ($0 ~ /Gradle Test Executor/) kind = "test-worker"
          else if ($0 ~ /aapt2/) kind = "aapt2"
          if (rss > peak[kind]) { peak[kind] = rss; cmd[kind] = $0 }
        }
        END {
          for (k in peak) printf "%d MiB %s %s\n", peak[k] / 1024, k, substr(cmd[k], 1, 140)
        }
      ' "$procs_file" | sort -nr
    else
      echo "no process samples"
    fi
    rm -f "$procs_file"
    if [ -s "$peak_file" ]; then
      start_peak="$(cat "$peak_file")"
      end_peak="$(read_memory_peak)"
      if [ -n "$end_peak" ]; then
        echo "memory.peak: $start_peak -> $end_peak bytes (delta $((end_peak - start_peak)))"
      fi
    fi
    rm -f "$peak_file"
    print_jvm_limits
    ;;
esac

exit 0

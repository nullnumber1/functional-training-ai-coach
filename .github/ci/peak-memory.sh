#!/usr/bin/env bash
# Report the runner's memory high-water mark around a CI job.
# memory.peak belongs to the runner service cgroup and is a high-water mark since that service
# started, not a per-job value: compare the "start" and "end" readings. It includes reclaimable
# page cache; "anon" from memory.stat is the part the OOM killer counts.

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

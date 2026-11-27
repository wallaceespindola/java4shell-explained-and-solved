#!/usr/bin/env bash
# List nodes with AVX-512 VBMI and the Java version in every running pod.
# Assumes Node Feature Discovery labels and `java` on the PATH of single-container pods.
set -uo pipefail

echo "Nodes advertising AVX-512 VBMI:"
kubectl get nodes -l feature.node.kubernetes.io/cpu-cpuid.AVX512VBMI=true -o name

echo
echo "Java runtime per pod:"
kubectl get pods -A --field-selector=status.phase=Running \
  -o jsonpath='{range .items[*]}{.metadata.namespace}{" "}{.metadata.name}{" "}{.spec.nodeName}{"\n"}{end}' |
while read -r ns pod node; do
  version="$(kubectl exec -n "$ns" "$pod" -- java -version 2>&1 | head -1)"
  echo "$ns/$pod on $node: ${version:-no java}"
done

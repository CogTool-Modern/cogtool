#!/bin/sh
# Check the timing helpers with the same ACT-R 6 image CogTool runs.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
CLISP=${COGTOOL_CLISP:-"$ROOT/clisp-mac-arm64/lisp.run"}
IMAGE=${COGTOOL_ACTR_IMAGE:-"$ROOT/clisp-mac-arm64/actr6.mem"}
cd "$ROOT"
exec "$CLISP" -M "$IMAGE" -q -norc -on-error exit -i tests/act-touch-timing-probe.lisp

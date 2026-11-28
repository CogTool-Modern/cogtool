#!/bin/sh
# Run from a compiled checkout on Apple Silicon macOS; JAVA_HOME may be set.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
WORK=$(mktemp -d "${TMPDIR:-/tmp}/cogtool-touch-smoke.XXXXXXXX")
trap 'rm -rf "$WORK"' EXIT HUP INT TERM
JAVA=${JAVA_HOME:+"$JAVA_HOME/bin/"}java
JAVAC=${JAVA_HOME:+"$JAVA_HOME/bin/"}javac
cd "$ROOT"
"$JAVAC" -cp "build:lib/*:lib/macintosh/swt-arm64.jar" -d "$WORK" tests/TouchPredictionSmoke.java
"$JAVA" -XstartOnFirstThread -cp "$WORK:build:lib/*:lib/macintosh/swt-arm64.jar" \
  edu.cmu.cs.hcii.cogtool.model.TouchPredictionSmoke

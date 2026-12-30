#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build/tests
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d build/tests app/src/main/java/app/thorfit/Compat.java tests/CompatTest.java
java -cp build/tests app.thorfit.CompatTest

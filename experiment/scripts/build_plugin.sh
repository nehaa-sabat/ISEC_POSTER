#!/bin/bash
# Compile our SPF plug-in (Java) into /work/build/isec.jar.
set -euo pipefail
JPF=/opt/jpf
rm -rf /work/build/classes && mkdir -p /work/build/classes
javac -g -source 8 -target 8 -nowarn -encoding UTF-8 \
  -cp "$JPF/jpf-core/build/jpf.jar:$JPF/jpf-symbc/build/jpf-symbc.jar" \
  -d /work/build/classes $(find /work/src/java -name '*.java')
jar cf /work/build/isec.jar -C /work/build/classes .
echo "built /work/build/isec.jar"

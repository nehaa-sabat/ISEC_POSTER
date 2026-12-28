#!/bin/bash
set -e

cat << 'EOF' > /tmp/get_sign.c
#include <klee/klee.h>

int get_sign(int x) {
  if (x == 0)
     return 0;
  if (x < 0)
     return -1;
  else
     return 1;
}

int main() {
  int a;
  klee_make_symbolic(&a, sizeof(a), "a");
  return get_sign(a);
}
EOF

clang -I /home/klee/klee_src/include -emit-llvm -c -g -O0 -Xclang -disable-O0-optnone /tmp/get_sign.c -o /tmp/get_sign.bc
klee /tmp/get_sign.bc
ls -la klee-last/
ktest-tool klee-last/test000001.ktest
ktest-tool klee-last/test000002.ktest
ktest-tool klee-last/test000003.ktest

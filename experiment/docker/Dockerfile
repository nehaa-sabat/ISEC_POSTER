# Symbolic PathFinder (SPF) build environment.
# SPF README: "please use Java 8"; jpf-core pinned to the commit the README links.
FROM eclipse-temurin:8-jdk-jammy

RUN apt-get update \
 && apt-get install -y --no-install-recommends git ant ca-certificates unzip \
 && rm -rf /var/lib/apt/lists/*

WORKDIR /opt/jpf
RUN git clone https://github.com/yannicnoller/jpf-core.git \
 && cd jpf-core && git checkout 0f2f2901cd0ae9833145c38fee57be03da90a64f
RUN git clone https://github.com/SymbolicPathFinder/jpf-symbc.git \
 && cd jpf-symbc && git rev-parse HEAD > /opt/jpf/jpf-symbc.commit

RUN mkdir -p /root/.jpf \
 && printf 'jpf-core = /opt/jpf/jpf-core\njpf-symbc = /opt/jpf/jpf-symbc\nextensions=${jpf-core},${jpf-symbc}\n' > /root/.jpf/site.properties

RUN cd jpf-core && ant build
RUN cd jpf-symbc && ant build

# Z3 (SPF's default solver) ships in jpf-symbc/lib but needs the OpenMP runtime.
RUN apt-get update \
 && apt-get install -y --no-install-recommends libgomp1 \
 && rm -rf /var/lib/apt/lists/*
ENV LD_LIBRARY_PATH=/opt/jpf/jpf-symbc/lib

# Kotlin compiler for our search plug-in (targets Java 8 bytecode).
RUN apt-get update \
 && apt-get install -y --no-install-recommends wget \
 && rm -rf /var/lib/apt/lists/* \
 && wget -q https://github.com/JetBrains/kotlin/releases/download/v2.1.0/kotlin-compiler-2.1.0.zip -O /tmp/kotlinc.zip \
 && unzip -q /tmp/kotlinc.zip -d /opt && rm /tmp/kotlinc.zip
ENV PATH=/opt/kotlinc/bin:$PATH

# SV-COMP Java benchmarks (java/ folder only).
RUN git clone --depth 1 --filter=blob:none --sparse https://gitlab.com/sosy-lab/benchmarking/sv-benchmarks.git /opt/sv-benchmarks \
 && cd /opt/sv-benchmarks && git sparse-checkout set java \
 && git rev-parse HEAD > /opt/sv-benchmarks.commit

WORKDIR /work

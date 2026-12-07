#!/usr/bin/env bash
# Builds the project and starts the server (RMI+JNDI, JMS broker, TCP/TLS operator room, UDP monitor).
# Optional argument: campus time for the demo, default MONDAY_09:30  (use "none" for the real time).
set -e
cd "$(dirname "$0")/.."
mvn -q -DskipTests install
cd server
if [ "${1:-MONDAY_09:30}" = "none" ]; then
  mvn -q exec:java
else
  mvn -q exec:java -Dnabdh.demoTime="${1:-MONDAY_09:30}"
fi

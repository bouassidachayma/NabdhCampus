#!/usr/bin/env bash
# Starts the graphical client. Arguments: [serverHost] [yourName]   (default: ask for the host)
set -e
cd "$(dirname "$0")/../client-gui"
mvn -q exec:java -Dexec.args="$*"

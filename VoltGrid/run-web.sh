#!/bin/sh
# Linux / macOS: compile and start the web version, then open http://localhost:8080
mkdir -p out
javac -cp "lib/*" -d out $(find src -name "*.java") || exit 1
java -cp "out:lib/*" voltgrid.web.WebApp

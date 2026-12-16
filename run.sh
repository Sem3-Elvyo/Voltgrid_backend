#!/bin/sh
# Linux / macOS: compile and run the terminal app. Put the MySQL Connector/J jar inside lib/ first.
mkdir -p out
javac -cp "lib/*" -d out $(find src -name "*.java") || exit 1
java -cp "out:lib/*" voltgrid.cli.Main

#!/bin/sh
# Compile everything (src + test) and run the tests.
#   ./run-tests.sh          unit tests (no database needed) + database tests if MySQL answers
# The database tests use their OWN database "voltgrid_test" (it is wiped each run), never your real "voltgrid".
mkdir -p out-test
javac -cp "lib/*" -d out-test $(find src test -name "*.java") || exit 1
echo "################ UNIT TESTS (no database) ################"
java -cp "out-test:lib/*" voltgrid.UnitTests || exit 1
echo
echo "################ DATABASE TESTS (MySQL, database voltgrid_test) ################"
java -Ddb.name=voltgrid_test -cp "out-test:lib/*" voltgrid.DbTests

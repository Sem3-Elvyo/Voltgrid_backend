@echo off
if not exist out-test mkdir out-test
dir /s /b src\*.java test\*.java > sources-test.txt
javac -cp "lib/*" -d out-test @sources-test.txt
if errorlevel 1 exit /b 1
echo ===== UNIT TESTS (no database) =====
java -cp "out-test;lib/*" voltgrid.UnitTests
if errorlevel 1 exit /b 1
echo ===== DATABASE TESTS (MySQL, database voltgrid_test) =====
java -Ddb.name=voltgrid_test -cp "out-test;lib/*" voltgrid.DbTests

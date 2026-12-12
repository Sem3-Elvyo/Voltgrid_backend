@echo off
REM Windows: compile and run the terminal app. Put the MySQL Connector/J jar inside lib\ first.
if not exist out mkdir out
dir /s /b src\*.java > sources.txt
javac -cp "lib/*" -d out @sources.txt
if errorlevel 1 exit /b 1
java -cp "out;lib/*" voltgrid.cli.Main

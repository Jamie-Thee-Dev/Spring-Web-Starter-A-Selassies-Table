#!/bin/sh
# Runs the suite, always builds the Allure report, then exits with the suite's own result,
# so a failing test still fails the container and the pipeline.
mvn -B test
suite_status=$?
mvn -B -q allure:report
exit $suite_status

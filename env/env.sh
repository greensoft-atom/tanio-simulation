#!/usr/bin/env bash
# Source this file:  . env/env.sh
# Sets up the project-local, offline toolchain (JDK 1.8.0_292, Maven 3.9.9, MySQL 8.0.28).
TANIO_HOME="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export TANIO_HOME
export JAVA_HOME="$TANIO_HOME/tools/jdk8u292"
export MAVEN_HOME="$TANIO_HOME/tools/apache-maven-3.9.9"
export MYSQL_HOME="$TANIO_HOME/tools/mysql-8.0.28"
export TANIO_M2_REPO="$TANIO_HOME/.m2repo"
export PATH="$JAVA_HOME/bin:$MAVEN_HOME/bin:$TANIO_HOME/env:$PATH"
# Maven: always offline, project-local repository, project settings.
export MAVEN_ARGS="-o -s $TANIO_HOME/env/maven/settings.xml -Dmaven.repo.local=$TANIO_M2_REPO"

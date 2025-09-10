#!/usr/bin/env bash

tmux \
    new-session  'mvn exec:java -pl server -Dexec.args="15000 0 A 10"' \; \
    split-window -h 'mvn exec:java -pl app -Dexec.args="1 localhost 15000 A"' \; \
    last-pane \; \
    split-window  'mvn exec:java -pl server -Dexec.args="15000 1 A 10"' \; \
    split-window  'mvn exec:java -pl server -Dexec.args="15000 2 A 10"' \; \
    select-pane -R

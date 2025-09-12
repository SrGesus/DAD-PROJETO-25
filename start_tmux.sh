#!/usr/bin/env bash

# Default vars
port=15000
capacity=10
server_count=3

# print usage
usage() {
    echo "Usage: $0 [-p | --port port] [-c | --capacity count] [-v]"
    echo "  -p,--port Set the port (default: $port)"
    echo "  -c,--capacity Set the max capacity (default: 10)"
    echo "  -n,--server-count Set the number of server nodes (default: 3)"
    echo "  -v  Enable verbose mode"
}

# Parse long options and convert to short options
for arg in "$@"; do
    shift
    case "$arg" in
        "--port")      set -- "$@" "-p" ;;
        "--capacity")     set -- "$@" "-c" ;;
        "--verbose")   set -- "$@" "-v" ;;
        "--server-count")   set -- "$@" "-n" ;;
        "--help")   set -- "$@" "-h" ;;
        *)            set -- "$@" "$arg" ;;
    esac
done

# Parse options
while getopts "p:c:v:n:h" opt; do
    case "$opt" in
        p)
            port="$OPTARG"
            ;;
        c)
            capacity="$OPTARG"
            ;;
        v)
            verbose=true
            ;;
        n)
            server_count="$OPTARG"
            ;;
        h)
            usage
            exit 0
            ;;
        *)
            usage
            exit 1
            ;;
    esac
done

echo "port         = " $port
echo "capacity     = " $capacity
echo "server count = " $server_count

ADDITIONAL_SERVERS_STR=()

for i in $(seq $(( $server_count - 1 ))); do 
    ADDITIONAL_SERVERS_STR+=("split-window" "mvn exec:java -pl server -Dexec.args='$port $i A $capacity'" ";")
done

tmux \
    new-session "mvn exec:java -pl server -Dexec.args=\"$port 0 A $capacity\"" \; \
    split-window -h "mvn exec:java -pl app -Dexec.args=\"1 localhost $port A\"" \; \
    last-pane \; "${ADDITIONAL_SERVERS_STR[@]}" \
    select-pane -R

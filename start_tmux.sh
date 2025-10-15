#!/usr/bin/env bash

# Default vars
port=16000
capacity=10
client_count=1
schedule=B
debug=false

# print usage
usage() {
    echo "Usage: $0 [-p | --port port] [-c | --capacity count] [-s | --schedule schedule] [-n | --client-count count] [-d]"
    echo " Options:"
    echo "  -p,--port Set the port (default: $port)"
    echo "  -c,--capacity Set the max capacity in meetings (default: 10)"
    echo "  -s,--schedule Set the schedule to be run (default: A)"
    echo "  -n,--client-count Set the number of clients to be run (default: 1)"
    echo "  -d  Run a console"
}

# Parse long options and convert to short options
for arg in "$@"; do
    shift
    case "$arg" in
        "--port")         set -- "$@" "-p" ;;
        "--capacity")     set -- "$@" "-c" ;;
        "--schedule")     set -- "$@" "-s" ;;
        "--client-count") set -- "$@" "-n" ;;
        "--help")         set -- "$@" "-h" ;;
        *)                set -- "$@" "$arg" ;;
    esac
done

# Parse options
while getopts "p:c:s:n:dh" opt; do
    case "$opt" in
        p)
            port="$OPTARG"
            ;;
        c)
            capacity="$OPTARG"
            ;;
        s)
            schedule="$OPTARG"
            ;;
        n)
            client_count="$OPTARG"
            ;;
        d)
            debug=true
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

case "$schedule" in
    A)
      server_count=3
      ;;
    B)
      server_count=6
      ;;
    *)
      echo "ERROR: Schedule must be either A or B."
      usage
      exit 1
      ;;
esac

ADDITIONAL_SERVERS=()

for i in $(seq 1 $(( server_count - 1 ))); do
    if [ $i -eq 4 ]; then
        ADDITIONAL_SERVERS+=("select-pane" "-U" ";" "select-pane" "-U" ";"  "select-pane" "-U" ";")
    fi
    ADDITIONAL_SERVERS+=("split-window" "mvn exec:java -pl server -Dexec.args='$port $i $schedule $capacity'" ";")
done

ADDITIONAL_CLIENTS=()

for i in $(seq 0 $(( client_count - 1 ))); do
    ADDITIONAL_CLIENTS+=("split-window" "mvn exec:java -pl app -Dexec.args='$i localhost $port $schedule'" ";")
done

ADDITIONAL_CONSOLE=()
if $debug; then
    ADDITIONAL_CONSOLE+=("split-window" "mvn exec:java -pl console -Dexec.args='localhost $port $schedule'" ";")
fi

# Run mvn clean install
mvn clean install

# Wait for mvn clean install
#wait $(jobs -p)

echo "port         = " "$port"
echo "capacity     = " "$capacity"
echo "schedule     = " "$schedule"
echo "client count = " "$client_count"
echo "console      = " "$debug"
echo

echo "${ADDITIONAL_SERVERS[@]}"

tmux \
    new-session "mvn exec:java -pl server -Dexec.args=\"$port 0 $schedule $capacity\"" \; \
    split-window -h "mvn exec:java -pl app -Dexec.args=\"1 localhost $port $schedule\"" \; \
    last-pane \; "${ADDITIONAL_SERVERS[@]}" \
    select-pane -R \; "${ADDITIONAL_CLIENTS[@]}" "${ADDITIONAL_CONSOLE[@]}"

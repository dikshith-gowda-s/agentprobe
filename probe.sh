#!/bin/zsh
# Starts KitePay + AgentProbe in the background, waits for both, runs a test suite, prints the report.
# Usage: ./probe.sh            (runs kitepay-basic)
#        ./probe.sh my-suite   (runs another suite)
source ~/.zshrc 2>/dev/null   # loads GEMINI_API_KEY for KitePay
SUITE=${1:-kitepay-basic}
LOGS=~/agentprobe/logs

wait_for() {  # wait_for <name> <url>
  echo -n "⏳ Waiting for $1"
  for i in {1..90}; do
    code=$(curl -s -o /dev/null -w "%{http_code}" "$2")
    if [ "$code" != "000" ]; then echo " ✅"; return 0; fi
    echo -n "."; sleep 2
  done
  echo " ❌ $1 did not start. Check $LOGS"; exit 1
}

colima status >/dev/null 2>&1 || colima start

if ! lsof -ti:8080 >/dev/null; then
  echo "🚀 Starting KitePay (log: logs/kitepay.log)"
  (cd ~/kitepay/backend && nohup ./mvnw spring-boot:run > $LOGS/kitepay.log 2>&1 &)
fi
if ! lsof -ti:8090 >/dev/null; then
  echo "🚀 Starting AgentProbe (log: logs/agentprobe.log)"
  (cd ~/agentprobe/backend && KITEPAY_TEST_EMAIL=probe@test.com KITEPAY_TEST_PASSWORD=ProbeTest123 \
     nohup ./mvnw spring-boot:run > $LOGS/agentprobe.log 2>&1 &)
fi

wait_for "KitePay"    "http://localhost:8080/api/auth/login"
wait_for "AgentProbe" "http://localhost:8090/api/suites"

echo "🧪 Running suite '$SUITE' (takes 1-2 min)..."
curl -sS -X POST "http://localhost:8090/api/runs?suite=$SUITE&target=kitepay&format=text" | tee $LOGS/last-report.txt

echo "\n📊 Opening the report: http://localhost:8090/runs/latest"
open http://localhost:8090/runs/latest

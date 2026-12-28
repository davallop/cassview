#!/usr/bin/env bash
# Only for disposable GitHub-hosted Linux runners.
set -euo pipefail
[[ ${GITHUB_ACTIONS:-} == true && ${LAB_RUNNER:-} == github-hosted ]] || exit 2
lab=$(mktemp -d)
node=
cleanup() {
  if [[ -n $node ]]; then docker rm -f "$node" >/dev/null || true; fi
  if [[ -s $lab/sshd.pid ]]; then sudo kill "$(cat "$lab/sshd.pid")" || true; fi
  rm -rf -- "$lab"
}
trap cleanup EXIT

# The client trusts this server only. The server requires the test client certificate.
pass=$(openssl rand -hex 20)
for side in server client; do
  keytool -genkeypair -alias "$side" -keyalg RSA -keysize 2048 -validity 1 \
    -dname "CN=$side" -ext SAN=ip:127.0.0.1,dns:localhost -storetype PKCS12 \
    -keystore "$lab/$side.p12" -storepass "$pass"
  keytool -exportcert -alias "$side" -keystore "$lab/$side.p12" \
    -storepass "$pass" -file "$lab/$side.cer"
done
keytool -importcert -noprompt -file "$lab/client.cer" -alias client \
  -keystore "$lab/trust.p12" -storetype PKCS12 -storepass "$pass"
node=$(docker create -p 127.0.0.1:9042:9042 -e CASSANDRA_CLUSTER_NAME=CassViewLab4 cassandra:4.1)
docker cp "$node:/etc/cassandra/cassandra.yaml" "$lab/cassandra.yaml"
sed -i -e 's/^authenticator:.*/authenticator: PasswordAuthenticator/' \
  -e 's/^authorizer:.*/authorizer: CassandraAuthorizer/' \
  -e '/^client_encryption_options:/,/^[^ #]/{ /^client_encryption_options:/d; /^ /d; }' "$lab/cassandra.yaml"
cat >> "$lab/cassandra.yaml" <<YAML

client_encryption_options:
    enabled: true
    optional: false
    require_client_auth: true
    store_type: PKCS12
    keystore: /etc/cassandra/server.p12
    keystore_password: $pass
    truststore: /etc/cassandra/trust.p12
    truststore_password: $pass
YAML
for file in server.p12 trust.p12 cassandra.yaml; do
  chmod 644 "$lab/$file"
  docker cp "$lab/$file" "$node:/etc/cassandra/$file"
done
docker start "$node"

# Limit the ephemeral SSH account to a local forward to this node.
ssh-keygen -q -t ed25519 -N '' -f "$lab/host"
ssh-keygen -q -t ed25519 -N '' -f "$lab/key"
printf '[127.0.0.1]:22288 ' > "$lab/known_hosts"
cat "$lab/host.pub" >> "$lab/known_hosts"
sudo useradd --system --create-home --shell /usr/sbin/nologin lab
sudo install -d /run/sshd
sudo install -m 644 "$lab/key.pub" /home/lab/authorized_keys
cat > "$lab/sshd.conf" <<CONF
ListenAddress 127.0.0.1
Port 22288
PidFile $lab/sshd.pid
HostKey $lab/host
UsePAM yes
AuthenticationMethods publickey
AllowUsers lab
AuthorizedKeysFile /home/lab/authorized_keys
PermitOpen 127.0.0.1:9042
MaxSessions 0
AllowTcpForwarding local
AllowStreamLocalForwarding no
CONF
sudo /usr/sbin/sshd -f "$lab/sshd.conf"
ready() {
  docker logs "$node" 2>&1 | grep -F 'Created default superuser' >/dev/null
}
for attempt in {1..60}; do
  if ready; then break; fi
  sleep 3
done
if ! ready; then
  docker logs "$node" 2>&1 | grep -Ei 'error|exception' | grep -vi password | tail -15
  exit 1
fi
export CASSVIEW_LAB_CERT="$lab/server.cer" CASSVIEW_LAB_PASSWORD=cassandra
export CASSVIEW_TEST_MTLS=true CASSVIEW_TEST_CLIENT="$lab/client.p12" CASSVIEW_TEST_CLIENT_PASSWORD="$pass"
export CASSVIEW_TEST_ROLES=true CASSVIEW_TEST_SSH=true
export CASSVIEW_TEST_SSH_KEY="$lab/key" CASSVIEW_TEST_KNOWN_HOSTS="$lab/known_hosts"
mvn -B -ntp -U -Dtest=TransportTest test

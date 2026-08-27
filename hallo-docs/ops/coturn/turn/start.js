const Turn = require("node-turn");

const server = new Turn({
  listeningIps: ["172.24.9.19"],
  relayIps: ["172.24.9.19"],
  listeningPort: 3478,
  minPort: 49152,
  maxPort: 65535,
  authMech: "long-term",
  credentials: { hallo: "hallo" },
  realm: "hallo",
  debugLevel: "INFO",
  // debugLevel: "TRACE",
});

server.start();
console.log("TURN server listening on 172.24.9.19:3478");

// fIPTV Sofort-Sync: Adresse und Eintrittskarte (eine Woche gültig) für /live, siehe _live.js
const { json, options, resolveIdentity } = require("./_backend");
const { issueLiveTicket } = require("./_live");

exports.handler = async (event) => {
  const cors = options(event);
  if (cors) return cors;
  let identity;
  try {
    identity = await resolveIdentity(event);
  } catch (error) {
    return json(401, { error: "unauthorized", message: error.message });
  }
  return json(200, issueLiveTicket(event, identity));
};

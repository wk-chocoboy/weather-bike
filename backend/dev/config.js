// Nombre maximal de demandes acceptées. Fenêtres glissantes.
// Ordre : IP par minute, toutes IP par minute, toutes IP sur 24 h.
export const quotas = {
 dev: {
  search: {perIP: 10, perMinute: 10, perDay: 300},
  route:  {perIP:  5, perMinute:  5, perDay: 200}
 },
 prod: {
  search: {perIP: 3, perMinute: 80, perDay: 2400},
  route:  {perIP: 2, perMinute: 30, perDay: 1600}
 }
};
for (const limits of Object.values(quotas)) for (const {perIP,perMinute,perDay} of Object.values(limits)) {
  if (![perIP,perMinute,perDay].every(n=>Number.isSafeInteger(n) && n>0)
      || perIP>perMinute || perMinute>perDay) throw Error("Quotas incohérents dans config.js");
}

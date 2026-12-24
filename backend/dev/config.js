// Nombre maximal de demandes acceptées. Fenêtres glissantes.
// Ordre : IP par minute, toutes IP par minute, toutes IP sur 24 h.
export const limits = {
  search: {perIP: 15, perMinute: 30, perDay: 900},
  route:  {perIP:  6, perMinute: 35, perDay: 1800}
};
for (const {perIP,perMinute,perDay} of Object.values(limits)) {
  if (![perIP,perMinute,perDay].every(n=>Number.isSafeInteger(n) && n>0)
      || perIP>perMinute || perMinute>perDay) throw Error("Quotas incohérents dans config.js");
}

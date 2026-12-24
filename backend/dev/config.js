// Nombre maximal de demandes acceptées. Fenêtres glissantes.
// Ordre : IP par minute, toutes IP par minute, toutes IP sur 24 h.
export const quotas = {
 dev: {
  search: {perIP: 15, perMinute: 30, perDay: 900},
  route:  {perIP:  6, perMinute: 35, perDay: 1800}
 },
 // Pilote interne avec la clé partagée et le DEV 0.1.32 toujours actif.
 prod: {
  search: {perIP: 3, perMinute: 3, perDay: 60},
  route:  {perIP: 2, perMinute: 3, perDay: 100}
 }
};
for (const limits of Object.values(quotas)) for (const {perIP,perMinute,perDay} of Object.values(limits)) {
  if (![perIP,perMinute,perDay].every(n=>Number.isSafeInteger(n) && n>0)
      || perIP>perMinute || perMinute>perDay) throw Error("Quotas incohérents dans config.js");
}

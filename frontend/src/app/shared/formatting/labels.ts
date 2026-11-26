const GAUGES: Record<string, string> = {
  ISSUER_CONCENTRATION: 'Plus gros émetteur',
  LARGE_EXPOSURES: 'Grandes expositions (> 5 %)',
  CARBON_INTENSITY: 'Intensité carbone',
  SECTOR_DEVIATION: 'Plus grand écart sectoriel',
};
const PARAMETERS: Record<string, string> = {
  issuerLimit: 'Poids maximal par émetteur',
  largeExposureAggregate: 'Total des émetteurs au-dessus de 5 %',
  carbonCeiling: 'Plafond carbone, en % du benchmark',
  sectorBand: 'Écart sectoriel maximal vs benchmark',
};
const RULES: Record<string, string> = {
  NORMATIVE_EXCLUSIONS: 'Exclusions normatives',
  SANCTIONS_RUSSIA: 'Sanctions Russie',
  ISSUER_CONCENTRATION: 'Concentration par émetteur',
  LARGE_EXPOSURES: 'Règle UCITS 5/10/40',
  CARBON_INTENSITY: 'Intensité carbone',
  SECTOR_DEVIATION: 'Écart sectoriel',
};

export const gaugeLabel = (code: string, fallback: string) => GAUGES[code] || fallback;
export const parameterLabel = (key: string, fallback: string) => PARAMETERS[key] || fallback;
export const ruleLabel = (code: string, fallback: string) => RULES[code] || fallback;
export const unitLabel = (unit: string) => (unit || '').replace('M EUR revenue', 'M€ de CA');

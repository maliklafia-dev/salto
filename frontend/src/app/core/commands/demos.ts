import { Demo } from '../api/api.models';
const order = (side: string, instrument: string, millions: number) => ({
  side,
  instrument,
  amountEur: millions * 1e6,
});
const WORLD = 'AMUNDI-WLD-CLIMATE';

const EUROPE_SWAPS = [
  {
    title: 'TotalEnergies → ASML, 5 M€',
    orders: [order('SELL', 'TotalEnergies', 5), order('BUY', 'ASML', 5)],
  },
  {
    title: 'TotalEnergies → Siemens, 2 M€',
    orders: [order('SELL', 'TotalEnergies', 2), order('BUY', 'Siemens', 2)],
  },
  { title: 'Achat ETF Matériaux, 3 M€', orders: [order('BUY', 'Materials', 3)] },
];
const WORLD_SWAPS = [
  {
    title: 'Microsoft → NVIDIA, 3 M€',
    orders: [order('SELL', 'Microsoft', 3), order('BUY', 'NVIDIA', 3)],
  },
  { title: 'Apple → Visa, 2 M€', orders: [order('SELL', 'Apple', 2), order('BUY', 'Visa', 2)] },
  { title: 'Achat ETF monde, 5 M€', orders: [order('BUY', 'WLD', 5)] },
];

export const examplesFor = (fundId: string | null) =>
  fundId === WORLD ? WORLD_SWAPS : EUROPE_SWAPS;

export function comparisonPresetFor(fundId: string | null) {
  const swaps = examplesFor(fundId);
  return swaps.slice(0, 3).map((swap) => ({ name: swap.title, orders: swap.orders }));
}

export function demosFor(fundId: string | null): Demo[] {
  const swaps = examplesFor(fundId);
  const [big, small] = swaps;
  const bigOrders = big.orders;
  const smallOrders = small.orders;
  const command = (capability: string, args: Record<string, unknown> = {}) => ({
    capability,
    arguments: { portfolioId: fundId, ...args },
  });
  return [
    {
      title: 'Exposition réelle',
      subtitle: 'Look-through des fonds détenus',
      prompt:
        fundId === WORLD
          ? "Quelle est notre exposition réelle par pays, en tenant compte de l'ETF monde détenu ?"
          : "Quelle est notre exposition réelle au secteur de l'énergie en tenant compte de nos fonds diversifiés ?",
      commands: [
        command(
          'look_through_exposure',
          fundId === WORLD
            ? { exposureType: 'COUNTRY' }
            : { exposureType: 'SECTOR', exposureValue: 'ENERGY' },
        ),
      ],
    },
    {
      title: big.title,
      subtitle: 'Impact sur le risque et verdict du mandat',
      prompt: `Si je fais le swap ${big.title}, quel impact sur ma tracking error ? Est-ce conforme à notre mandat ?`,
      commands: [
        command('simulate_portfolio_impact', { proposedOrders: bigOrders }),
        command('check_pretrade_compliance', { proposedOrders: bigOrders }),
      ],
    },
    {
      title: 'Quelle taille maximale ?',
      subtitle: 'Plus grand montant conforme du même swap',
      prompt: `Quelle est la taille maximale conforme pour le swap ${big.title} ?`,
      commands: [command('find_max_compliant_size', { proposedOrders: bigOrders })],
    },
    {
      title: 'Cockpit du mandat',
      subtitle: 'Marges restantes sur chaque limite',
      prompt: 'Montre-moi le cockpit du mandat : où sont les marges les plus faibles ?',
      commands: [command('get_mandate_cockpit')],
    },
    {
      title: 'Comparer trois options',
      subtitle: 'Risque, carbone, rotation et verdict',
      prompt:
        'Compare ces trois options de réallocation : ' +
        swaps.map((swap) => swap.title).join(' ; ') +
        '.',
      commands: [
        command('compare_scenarios', {
          scenarioInputs: swaps.map((swap) => ({ name: swap.title, orders: swap.orders })),
        }),
      ],
    },
    {
      title: 'Et si la limite émetteur passait à 15 % ?',
      subtitle: 'Bac à sable : hypothétique',
      prompt: `Et si la limite par émetteur passait à 15 %, le swap ${big.title} serait-il conforme ?`,
      commands: [
        command('check_pretrade_compliance', {
          proposedOrders: bigOrders,
          limitOverrides: { issuerLimit: 15 },
        }),
      ],
    },
    {
      title: "Préparer le brouillon d'ordres",
      subtitle: `${small.title}, après validation`,
      prompt: `C'est validé, prépare le brouillon d'ordres pour ${small.title}.`,
      commands: [command('prepare_order_draft', { proposedOrders: smallOrders })],
    },
  ];
}

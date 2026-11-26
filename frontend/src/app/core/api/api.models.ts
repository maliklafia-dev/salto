export interface PortfolioSummary {
  id: string;
  name: string;
  [key: string]: unknown;
}
export interface RequestOptions {
  portfolioId?: string | null;
  signal?: AbortSignal;
}
export interface Order {
  side: string;
  instrument: string;
  amountEur: number;
  [key: string]: unknown;
}
export interface CapabilityCommand {
  capability: string;
  arguments: Record<string, unknown>;
}
export interface Demo {
  title: string;
  subtitle: string;
  prompt: string;
  commands: CapabilityCommand[];
}
export interface ToolWidget {
  type: string;
  data: any;
}
export interface ChatResponse {
  reply: string;
  widgets: ToolWidget[];
  trace?: any;
}

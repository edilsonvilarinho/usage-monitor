import type { CSSProperties } from 'react';
import type { AppRingArc } from './AppUsageRing';

/** Subagent moons (#710): `MOONS` in the full strip, `SINGLE_COUNT` for a minimized account. */
export type GargantuaAgentStyle = 'MOONS' | 'SINGLE_COUNT';

/** HUD-only decorative scene around fixed, faithful quota arcs. */
export interface AppGargantuaRingProps {
  arcs: AppRingArc[];
  size?: number;
  stroke?: number;
  gap?: number;
  provider?: string;
  /** A colour readable over the always-dark core; preserves the account's choice. */
  providerColor?: string;
  active?: boolean;
  refreshing?: boolean;
  attentionIndex?: number;
  /** Running subagents of the account (#710): one moon each outside the ring, max 5, then "+N". 0 draws none. */
  agentCount?: number;
  /** `MOONS` in the full strip; `SINGLE_COUNT` for a minimized account (one moon carrying the count). */
  agentStyle?: GargantuaAgentStyle;
  /** Off by default for deterministic captures. */
  continuous?: boolean;
  reduced?: boolean;
  label?: string;
  style?: CSSProperties;
}

export declare function AppGargantuaRing(props: AppGargantuaRingProps): JSX.Element;

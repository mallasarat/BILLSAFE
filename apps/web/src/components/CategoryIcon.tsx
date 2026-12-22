import {
  BatteryCharging,
  Car,
  CircleDot,
  Droplets,
  Flame,
  Headphones,
  Laptop,
  Microwave,
  Package,
  Refrigerator,
  Smartphone,
  Snowflake,
  Tablet,
  Tv,
  WashingMachine,
} from 'lucide-react';
import type { AssetCategory } from '@billsafe/core';

const CATEGORY_STYLE: Record<
  AssetCategory,
  { icon: typeof Package; bg: string; fg: string }
> = {
  ac: { icon: Snowflake, bg: 'bg-sky-100 border-sky-300/70', fg: 'text-sky-800' },
  refrigerator: { icon: Refrigerator, bg: 'bg-cyan-100 border-cyan-300/70', fg: 'text-cyan-800' },
  washing_machine: { icon: WashingMachine, bg: 'bg-indigo-100 border-indigo-300/70', fg: 'text-indigo-800' },
  ro_purifier: { icon: Droplets, bg: 'bg-tint-mint border-brand-200', fg: 'text-brand-800' },
  water_heater: { icon: Flame, bg: 'bg-orange-100 border-orange-300/70', fg: 'text-pop-orange' },
  tv: { icon: Tv, bg: 'bg-tint-violet border-pop-violet/30', fg: 'text-pop-violet' },
  smartphone: { icon: Smartphone, bg: 'bg-tint-lime border-lime-400/70', fg: 'text-ink' },
  laptop: { icon: Laptop, bg: 'bg-ink border-ink', fg: 'text-mint' },
  tablet: { icon: Tablet, bg: 'bg-slate-100 border-slate-300/80', fg: 'text-ink' },
  inverter_battery: { icon: BatteryCharging, bg: 'bg-tint-cream border-amber-300/80', fg: 'text-amber-800' },
  tyres: { icon: CircleDot, bg: 'bg-stone-200/80 border-stone-300', fg: 'text-ink' },
  vehicle: { icon: Car, bg: 'bg-emerald-100 border-emerald-300/80', fg: 'text-brand-800' },
  audio: { icon: Headphones, bg: 'bg-pink-100 border-pink-300/70', fg: 'text-pink-800' },
  microwave: { icon: Microwave, bg: 'bg-amber-100 border-amber-300/70', fg: 'text-amber-900' },
  other: { icon: Package, bg: 'bg-canvas border-line-strong', fg: 'text-ink-muted' },
};

export function CategoryIcon({
  category,
  size = 'md',
}: {
  category: AssetCategory;
  size?: 'sm' | 'md' | 'lg';
}) {
  const cfg = CATEGORY_STYLE[category] ?? CATEGORY_STYLE.other;
  const Icon = cfg.icon;
  const dims =
    size === 'sm'
      ? 'h-9 w-9 rounded-xl'
      : size === 'lg'
      ? 'h-12 w-12 rounded-2xl'
      : 'h-10 w-10 rounded-2xl';
  const iconSize = size === 'sm' ? 'h-4 w-4' : size === 'lg' ? 'h-5 w-5' : 'h-4 w-4';

  return (
    <span
      aria-hidden="true"
      className={`inline-flex shrink-0 items-center justify-center border ${dims} ${cfg.bg} ${cfg.fg}`}
    >
      <Icon className={iconSize} strokeWidth={2.25} />
    </span>
  );
}

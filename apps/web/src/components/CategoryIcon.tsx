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

const CATEGORY_ICON: Record<AssetCategory, typeof Package> = {
  ac: Snowflake,
  refrigerator: Refrigerator,
  washing_machine: WashingMachine,
  ro_purifier: Droplets,
  water_heater: Flame,
  tv: Tv,
  smartphone: Smartphone,
  laptop: Laptop,
  tablet: Tablet,
  inverter_battery: BatteryCharging,
  tyres: CircleDot,
  vehicle: Car,
  audio: Headphones,
  microwave: Microwave,
  other: Package,
};

export function CategoryIcon({
  category,
  size = 'md',
}: {
  category: AssetCategory;
  size?: 'sm' | 'md' | 'lg';
}) {
  const Icon = CATEGORY_ICON[category] ?? Package;
  const dims =
    size === 'sm'
      ? 'h-9 w-9'
      : size === 'lg'
        ? 'h-11 w-11'
        : 'h-10 w-10';
  const iconSize = size === 'sm' ? 'h-4 w-4' : size === 'lg' ? 'h-5 w-5' : 'h-[18px] w-[18px]';

  return (
    <span
      aria-hidden="true"
      className={`inline-flex shrink-0 items-center justify-center rounded-[4px] border border-line bg-surface-muted text-ink ${dims}`}
    >
      <Icon className={iconSize} strokeWidth={1.65} />
    </span>
  );
}

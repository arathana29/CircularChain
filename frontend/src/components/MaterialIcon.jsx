import {
  BatteryCharging,
  Cable,
  CircuitBoard,
  Cog,
  Layers,
  Package,
  Recycle,
} from 'lucide-react';

const ICONS = {
  PCB: CircuitBoard,
  CABLE: Cable,
  BATTERY: BatteryCharging,
  MOTOR: Cog,
  ALUMINIUM: Layers,
  PLASTIC: Recycle,
};

export default function MaterialIcon({ code, size = 20, ...rest }) {
  const Icon = ICONS[code] || Package;
  return <Icon size={size} strokeWidth={1.8} aria-hidden="true" {...rest} />;
}

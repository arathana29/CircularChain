import { m } from 'framer-motion';
import { useReducedMotion } from 'framer-motion';

export default function AnimatedBar({ value = 0, max = 100, className = 'progress' }) {
  const reduce = useReducedMotion();
  const pct = Math.max(0, Math.min(100, (value / max) * 100));
  if (reduce) {
    return (
      <div className={className}>
        <div className="progress-bar" style={{ width: `${pct}%` }} />
      </div>
    );
  }
  return (
    <div className={className}>
      <m.div
        className="progress-bar"
        initial={{ width: 0 }}
        animate={{ width: `${pct}%` }}
        transition={{ duration: 0.5, ease: [0.2, 0, 0, 1] }}
      />
    </div>
  );
}

import { m, useSpring, useTransform, useInView } from 'framer-motion';
import { useEffect, useRef } from 'react';
import { useReducedMotion } from 'framer-motion';

export default function CountUp({ value, duration = 0.9, format = (v) => Math.round(v).toLocaleString('en-IN') }) {
  const ref = useRef(null);
  const inView = useInView(ref, { once: true });
  const reduce = useReducedMotion();
  const spring = useSpring(0, { duration: duration * 1000, bounce: 0 });
  const display = useTransform(spring, (v) => format(v));

  useEffect(() => {
    if (inView && !reduce) spring.set(Number(value) || 0);
    else spring.set(Number(value) || 0);
  }, [inView, value, spring, reduce]);

  if (reduce) return <span ref={ref}>{format(Number(value) || 0)}</span>;
  return <m.span ref={ref}>{display}</m.span>;
}

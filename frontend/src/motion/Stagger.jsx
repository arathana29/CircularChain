import { m } from 'framer-motion';
import { useReducedMotion } from 'framer-motion';

const containerVariants = {
  hidden: {},
  show: { transition: { staggerChildren: 0.06, delayChildren: 0.02 } },
};
const itemVariants = {
  hidden: { opacity: 0, y: 10 },
  show: { opacity: 1, y: 0, transition: { duration: 0.24, ease: [0.2, 0, 0, 1] } },
};

export default function Stagger({ children, className, as: Tag = 'div' }) {
  const reduce = useReducedMotion();
  if (reduce) return <Tag className={className}>{children}</Tag>;
  return (
    <m.div className={className} variants={containerVariants} initial="hidden" animate="show">
      {Array.isArray(children)
        ? children.map((c, i) => (
            <m.div key={i} variants={itemVariants}>
              {c}
            </m.div>
          ))
        : children}
    </m.div>
  );
}

import { useMemo } from 'react'
import { motion, MotionConfig } from 'motion/react'

type AnimateBy = 'words' | 'letters'
type Direction = 'top' | 'bottom' | 'left' | 'right'

interface BlurTextProps {
  text: string
  className?: string
  animateBy?: AnimateBy
  direction?: Direction
  delay?: number
  duration?: number
  blur?: number
  distance?: number
  decorative?: boolean
}

const DIRECTIONS: Record<Direction, { x: number; y: number }> = {
  top: { x: 0, y: -1 },
  bottom: { x: 0, y: 1 },
  left: { x: -1, y: 0 },
  right: { x: 1, y: 0 },
}

export function BlurText({
  text,
  className,
  animateBy = 'words',
  direction = 'top',
  delay = 200,
  duration = 0.35,
  blur = 10,
  distance = 50,
  decorative = false,
}: BlurTextProps) {
  const pieces = useMemo(
    () => animateBy === 'letters' ? Array.from(text) : text.split(/(\s+)/),
    [animateBy, text],
  )
  const axis = DIRECTIONS[direction]

  return (
    <MotionConfig reducedMotion="user">
      <span
        className={className}
        aria-hidden={decorative || undefined}
        aria-label={decorative ? undefined : text}
      >
        {pieces.map((piece, index) => (
          <motion.span
            aria-hidden="true"
            // The index is stable because pieces are derived from immutable display text.
            key={`${piece}-${index}`}
            initial={{
              filter: `blur(${Math.max(0, blur)}px)`,
              opacity: 0,
              x: axis.x * distance,
              y: axis.y * distance,
            }}
            animate={{ filter: 'blur(0px)', opacity: 1, x: 0, y: 0 }}
            transition={{
              duration,
              delay: (index * Math.max(0, delay)) / 1000,
              ease: [0.33, 1, 0.68, 1],
            }}
            style={{ display: 'inline-block', whiteSpace: 'pre', willChange: 'transform, filter, opacity' }}
          >
            {piece}
          </motion.span>
        ))}
      </span>
    </MotionConfig>
  )
}

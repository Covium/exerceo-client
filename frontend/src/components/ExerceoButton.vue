<template>
  <button
    type="button"
    class="workout-button group text-gold-400 focus-visible:outline-gold-400 relative block aspect-square w-full max-w-100 overflow-visible rounded-full focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-solid"
    :disabled="spell !== null || marking"
    :aria-label="`${label} ${hint}`"
    @click="cast"
  >
    <span
      aria-hidden="true"
      class="workout-decoration pointer-events-none absolute inset-[1.5px]"
    >
      <img
        :src="exerceoMark"
        alt=""
        class="absolute top-1/2 left-0 w-full -translate-y-1/2 opacity-25"
      />
      <img
        ref="starGlow"
        :src="exerceoMark"
        alt=""
        class="workout-star-glow absolute top-1/2 left-0 w-full -translate-y-1/2"
      />
      <svg
        v-if="spell === null || arcInFlight"
        viewBox="0 0 100 100"
        class="absolute inset-0 size-full overflow-visible motion-reduce:hidden"
      >
        <defs>
          <linearGradient
            :id="trailGradientId"
            gradientUnits="userSpaceOnUse"
            x1="100"
            y1="50"
            x2="79"
            y2="10"
          >
            <stop offset="0" stop-color="var(--color-gold-50)" />
            <stop offset="0.24" stop-color="var(--color-gold-200)" />
            <stop
              offset="0.65"
              stop-color="var(--color-gold-400)"
              stop-opacity="0.7"
            />
            <stop
              offset="1"
              stop-color="var(--color-gold-500)"
              stop-opacity="0"
            />
          </linearGradient>
        </defs>
        <g ref="orbit" class="workout-orbit">
          <path
            ref="trail"
            class="workout-trail"
            d="M 100 50 A 50 50 0 1 0 0 50 A 50 50 0 1 0 100 50"
            fill="none"
            :stroke="`url(#${trailGradientId})`"
            stroke-linecap="round"
          />
        </g>
      </svg>
    </span>
    <span
      aria-hidden="true"
      class="pointer-events-none absolute inset-8 flex flex-col items-center justify-center gap-1 text-center"
      :class="spell ? 'opacity-75' : 'opacity-100'"
    >
      <span
        class="workout-text-reflection font-display text-shadow-ebony-950 text-[clamp(2rem,12vw,3.75rem)] leading-none text-shadow-md"
        :data-reflection="label"
      >
        {{ label }}
      </span>
      <span
        class="workout-text-reflection text-vanilla-100 text-shadow-ebony-950 text-sm text-shadow-md"
        :data-reflection="hint"
      >
        {{ hint }}
      </span>
    </span>
  </button>
  <span class="sr-only" role="status">{{
    spell ? `${label} ${hint}` : ''
  }}</span>
</template>

<script setup lang="ts">
import {
  computed,
  nextTick,
  onBeforeUnmount,
  ref,
  useId,
  useTemplateRef,
  watch,
} from 'vue';
import { useFluent } from 'fluent-vue';
import exerceoMark from '@/assets/exerceo-mark.png';

const props = defineProps<{
  spell: string | null;
}>();
const emit = defineEmits<{
  cast: [];
}>();

const { $t, $ta } = useFluent();
const trailGradientId = useId();
const messageId = computed(() => props.spell ?? 'exerceo-button');
const label = computed(() => $t(messageId.value));
const hint = computed(() => $ta(messageId.value).hint);

const orbit = useTemplateRef<SVGGElement>('orbit');
const trail = useTemplateRef<SVGPathElement>('trail');
const starGlow = useTemplateRef<HTMLImageElement>('starGlow');
const marking = ref(false);
const arcInFlight = ref(false);
let completionAnimations: Animation[] = [];

function captureCompletion() {
  const wheel = orbit.value;
  const dash = trail.value;
  const star = starGlow.value;
  if (
    !wheel ||
    !dash ||
    !star ||
    window.matchMedia('(prefers-reduced-motion: reduce)').matches
  ) {
    return null;
  }

  const wheelStyle = getComputedStyle(wheel);
  const dashStyle = getComputedStyle(dash);
  const starStyle = getComputedStyle(star);
  const starAngle = Number.parseFloat(
    wheelStyle.getPropertyValue('--star-angle'),
  );
  let angle = starAngle;
  if (wheelStyle.transform !== 'none') {
    const matrix = new DOMMatrixReadOnly(wheelStyle.transform);
    angle = (Math.atan2(matrix.b, matrix.a) * 180) / Math.PI;
  }
  const remaining = (starAngle - angle + 360) % 360;
  const arcOpacity = Number(dashStyle.opacity);
  const travel =
    arcOpacity > 0.02 && remaining > 0.5
      ? Math.round(180 + (680 * remaining) / 360)
      : 0;

  return {
    wheel,
    dash,
    star,
    angle,
    remaining,
    travel,
    arcOpacity,
    dashArray: dashStyle.strokeDasharray,
    starOpacity: Number(starStyle.opacity),
    settledOpacity: Number(
      starStyle.getPropertyValue('--workout-star-opacity'),
    ),
  };
}

function finishCompletion() {
  for (const animation of completionAnimations) {
    animation.onfinish = null;
    animation.cancel();
  }
  completionAnimations = [];
  arcInFlight.value = false;
}

function playCompletion(
  start: NonNullable<ReturnType<typeof captureCompletion>>,
) {
  if (start.travel > 0) {
    const options = {
      duration: start.travel,
      easing: 'cubic-bezier(0.18, 0.6, 0.35, 1)',
      fill: 'forwards',
    } as const;
    const turn = start.wheel.animate(
      {
        transform: [
          `rotate(${start.angle}deg)`,
          `rotate(${start.angle + start.remaining}deg)`,
        ],
      },
      options,
    );
    const taper = start.dash.animate(
      {
        strokeDasharray: [start.dashArray, '0 315'],
        opacity: [start.arcOpacity, 0],
      },
      options,
    );
    turn.onfinish = () => {
      arcInFlight.value = false;
    };
    completionAnimations.push(turn, taper);
  }

  const duration = start.travel + 850;
  const normal = 'brightness(1)';
  const bright = 'brightness(2) drop-shadow(0 0 9px var(--color-gold-200))';
  const initialGlow = { opacity: start.starOpacity, filter: normal };
  const flare = { opacity: start.settledOpacity, filter: bright };
  const flash = start.star.animate(
    [
      { ...initialGlow, offset: 0 },
      ...(start.travel
        ? [{ ...initialGlow, offset: start.travel / duration }]
        : []),
      { ...flare, offset: (start.travel + 100) / duration },
      {
        ...flare,
        offset: (start.travel + 255) / duration,
        easing: 'ease-in-out',
      },
      { opacity: start.settledOpacity, filter: normal, offset: 1 },
    ],
    { duration, fill: 'forwards' },
  );
  flash.onfinish = finishCompletion;
  completionAnimations.push(flash);
}

async function cast() {
  if (props.spell !== null || marking.value) {
    return;
  }

  const start = captureCompletion();
  marking.value = true;
  arcInFlight.value = start !== null && start.travel > 0;
  emit('cast');
  await nextTick();
  marking.value = false;

  if (start && props.spell !== null && starGlow.value === start.star) {
    playCompletion(start);
  } else {
    arcInFlight.value = false;
  }
}

watch(
  () => props.spell,
  (spell) => {
    if (spell === null) {
      finishCompletion();
    }
  },
);
onBeforeUnmount(finishCompletion);
</script>

<style scoped>
.workout-button {
  --workout-loop-duration: 5s;
}

.workout-decoration {
  --star-angle: -53.54deg;
  --workout-star-opacity: 0.9;
}

.workout-orbit {
  transform-origin: center;
}

.workout-trail {
  stroke-width: 0.9;
  stroke-dasharray: 0 315;
  opacity: 0;
  filter: drop-shadow(0 0 4px var(--color-gold-300));
}

.workout-star-glow {
  /* Brighten only the star in the source artwork. */
  opacity: 0;
  mask-image: radial-gradient(
    circle closest-side at 79.71% 15.34%,
    black 45%,
    transparent 100%
  );
}

.workout-button:disabled {
  cursor: default;
}

.workout-button:disabled .workout-star-glow {
  opacity: var(--workout-star-opacity);
}

.workout-button:enabled .workout-text-reflection {
  position: relative;
  isolation: isolate;
}

.workout-button:enabled .workout-text-reflection::after {
  position: absolute;
  z-index: -1;
  inset: 0;
  content: attr(data-reflection);
  background-image:
    radial-gradient(
      ellipse at 44% 34%,
      transparent 26%,
      color-mix(in srgb, currentColor 15%, white) 45%,
      transparent 65%
    ),
    radial-gradient(
      ellipse at 56% 65%,
      transparent 23%,
      color-mix(in srgb, currentColor 40%, white) 43%,
      transparent 64%
    );
  background-size:
    2.8em 0.98em,
    4.1em 1.15em;
  background-position:
    -0.35em -0.08em,
    1.35em -0.12em;
  background-repeat: repeat-x;
  background-clip: text;
  -webkit-text-fill-color: transparent;
  text-shadow: none;
  opacity: 0.88;
  filter: drop-shadow(
      0 0 0.09em color-mix(in srgb, currentColor 70%, transparent)
    )
    drop-shadow(0 0 0.2em color-mix(in srgb, currentColor 38%, transparent));
}

@media (prefers-reduced-motion: no-preference) {
  .workout-button:enabled .workout-orbit {
    animation: workout-orbit var(--workout-loop-duration) infinite;
  }

  .workout-button:enabled .workout-trail {
    animation: workout-trail var(--workout-loop-duration) ease-in-out infinite;
  }

  .workout-button:enabled .workout-star-glow {
    animation: workout-star-glow var(--workout-loop-duration) ease-in-out
      infinite;
  }

  .workout-button:enabled .workout-text-reflection::after {
    animation: workout-text-ripple 4.5s ease-in-out infinite alternate;
  }
}

@keyframes workout-orbit {
  from,
  20% {
    transform: rotate(var(--star-angle));
    animation-timing-function: cubic-bezier(0.24, 0, 0.76, 1);
  }

  86%,
  to {
    transform: rotate(calc(var(--star-angle) + 1turn));
  }
}

@keyframes workout-trail {
  /* The gap exceeds the path circumference. Hide the round cap at rest. */
  from,
  20%,
  86%,
  to {
    stroke-dasharray: 0 315;
    opacity: 0;
  }

  21.5%,
  84.5% {
    opacity: 1;
  }

  53% {
    stroke-dasharray: 47.1 315;
  }
}

@keyframes workout-star-glow {
  /* Reset the loop while the star is holding at full glow. */
  from,
  7%,
  97%,
  to {
    opacity: var(--workout-star-opacity);
  }

  39% {
    opacity: 0;
  }

  81% {
    opacity: 0;
    animation-timing-function: cubic-bezier(0.25, 0.45, 0.45, 1);
  }
}

@keyframes workout-text-ripple {
  52% {
    background-size:
      3em 1.03em,
      3.9em 1.11em;
    background-position:
      0.2em 0.1em,
      0.8em -0.02em;
  }

  to {
    background-size:
      2.7em 1.16em,
      4.3em 0.99em;
    background-position:
      0.9em -0.16em,
      0.35em 0.12em;
  }
}
</style>

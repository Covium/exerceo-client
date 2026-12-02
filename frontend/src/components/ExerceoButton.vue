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
      <svg
        ref="starGlow"
        :viewBox="starViewBox"
        class="workout-star-light workout-star-glow"
      >
        <image :href="exerceoMark" width="400" height="464" />
      </svg>
      <svg
        v-if="flaring"
        ref="starFlare"
        :viewBox="starViewBox"
        class="workout-star-light workout-star-flare motion-reduce:hidden"
      >
        <image :href="exerceoMark" width="400" height="464" />
      </svg>
      <span
        v-if="spell === null || arcInFlight"
        class="absolute -inset-2 overflow-hidden motion-reduce:hidden"
      >
        <span ref="orbit" class="workout-orbit absolute inset-2">
          <span ref="trail" class="workout-trail absolute inset-0">
            <span class="workout-trail-window">
              <span ref="sweep" class="workout-trail-sweep">
                <svg viewBox="75 5 30 50" class="workout-arc">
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
                  <path
                    d="M 100 50 A 50 50 0 0 0 79.389 9.549"
                    fill="none"
                    :stroke="'url(#' + trailGradientId + ')'"
                    stroke-width="0.9"
                    stroke-linecap="round"
                  />
                </svg>
              </span>
            </span>
          </span>
        </span>
      </span>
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
const starViewBox = '247.664 0 142.352 142.352';
const messageId = computed(() => props.spell ?? 'exerceo-button');
const label = computed(() => $t(messageId.value));
const hint = computed(() => $ta(messageId.value).hint);

const orbit = useTemplateRef<HTMLSpanElement>('orbit');
const trail = useTemplateRef<HTMLSpanElement>('trail');
const sweep = useTemplateRef<HTMLSpanElement>('sweep');
const starGlow = useTemplateRef<SVGSVGElement>('starGlow');
const starFlare = useTemplateRef<SVGSVGElement>('starFlare');
const marking = ref(false);
const arcInFlight = ref(false);
const flaring = ref(false);
let completionAnimations: Animation[] = [];

function rotationAngle(transform: string) {
  if (transform === 'none') {
    return 0;
  }
  const matrix = new DOMMatrixReadOnly(transform);
  return (Math.atan2(matrix.b, matrix.a) * 180) / Math.PI;
}

function captureCompletion() {
  const wheel = orbit.value;
  const alignment = trail.value;
  const reveal = sweep.value;
  const star = starGlow.value;
  if (
    !wheel ||
    !alignment ||
    !reveal ||
    !star ||
    window.matchMedia('(prefers-reduced-motion: reduce)').matches
  ) {
    return null;
  }

  const wheelStyle = getComputedStyle(wheel);
  const trailStyle = getComputedStyle(alignment);
  const starStyle = getComputedStyle(star);
  const starAngle = Number.parseFloat(
    wheelStyle.getPropertyValue('--star-angle'),
  );
  const angle =
    wheelStyle.transform === 'none'
      ? starAngle
      : rotationAngle(wheelStyle.transform);
  const remaining = (starAngle - angle + 360) % 360;
  const arcOpacity = Number(trailStyle.opacity);
  const travel =
    arcOpacity > 0.02 && remaining > 0.5
      ? Math.round(180 + (680 * remaining) / 360)
      : 0;

  return {
    wheel,
    alignment,
    reveal,
    star,
    angle,
    remaining,
    travel,
    arcOpacity,
    sweepAngle: rotationAngle(getComputedStyle(reveal).transform),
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
  flaring.value = false;
}

function playCompletion(
  start: NonNullable<ReturnType<typeof captureCompletion>>,
  flare: SVGSVGElement,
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
    const align = start.alignment.animate(
      {
        transform: [`rotate(${-start.sweepAngle}deg)`, 'rotate(0deg)'],
        opacity: [start.arcOpacity, 0],
      },
      options,
    );
    const retract = start.reveal.animate(
      { transform: [`rotate(${start.sweepAngle}deg)`, 'rotate(0deg)'] },
      options,
    );
    turn.onfinish = () => {
      arcInFlight.value = false;
    };
    completionAnimations.push(turn, align, retract);
  }

  const duration = start.travel + 850;
  const arrival = start.travel / duration;
  const peak = (start.travel + 100) / duration;
  const options = { duration, fill: 'forwards' } as const;
  const settle = start.star.animate(
    [
      { opacity: start.starOpacity, offset: 0 },
      ...(arrival ? [{ opacity: start.starOpacity, offset: arrival }] : []),
      { opacity: start.settledOpacity, offset: peak },
      { opacity: start.settledOpacity, offset: 1 },
    ],
    options,
  );
  const flash = flare.animate(
    [
      { opacity: 0, offset: 0 },
      ...(arrival ? [{ opacity: 0, offset: arrival }] : []),
      { opacity: start.settledOpacity, offset: peak },
      {
        opacity: start.settledOpacity,
        offset: (start.travel + 255) / duration,
        easing: 'ease-in-out',
      },
      { opacity: 0, offset: 1 },
    ],
    options,
  );
  flash.onfinish = finishCompletion;
  completionAnimations.push(settle, flash);
}

async function cast() {
  if (props.spell !== null || marking.value) {
    return;
  }

  const start = captureCompletion();
  marking.value = true;
  arcInFlight.value = start !== null && start.travel > 0;
  flaring.value = start !== null;
  emit('cast');
  await nextTick();
  marking.value = false;

  if (start && props.spell !== null && starFlare.value) {
    playCompletion(start, starFlare.value);
  } else {
    finishCompletion();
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
  will-change: transform;
}

.workout-arc {
  /* Match the SVG view box to the area occupied by the longest arc. */
  position: absolute;
  top: 5%;
  left: 75%;
  width: 30%;
  height: 50%;
  overflow: visible;
  filter: drop-shadow(0 0 4px var(--color-gold-300));
}

.workout-trail {
  --sweep-direction: -1;
  opacity: 0;
  will-change: transform, opacity;
}

.workout-trail-window {
  /* The fixed window reveals the arc without changing the SVG stroke. */
  position: absolute;
  inset: 50% -5% -5% 50%;
  overflow: hidden;
  mask-image: linear-gradient(transparent, black 5px);
}

.workout-trail-sweep {
  --sweep-direction: 1;
  position: absolute;
  /* The window spans 55% of the orbit, so restore the full size and center. */
  top: calc(-50% / 0.55);
  left: calc(-50% / 0.55);
  width: calc(100% / 0.55);
  height: calc(100% / 0.55);
  will-change: transform;
}

.workout-star-light {
  /* The cropped view box aligns this small layer with the star in the artwork. */
  position: absolute;
  top: -8%;
  left: 61.916%;
  width: 35.588%;
  aspect-ratio: 1;
  overflow: hidden;
  opacity: 0;
  mask-image: radial-gradient(circle closest-side, black 45%, transparent 100%);
}

.workout-star-flare {
  filter: brightness(2) drop-shadow(0 0 9px var(--color-gold-200));
  will-change: opacity;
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
    animation:
      workout-trail-reveal var(--workout-loop-duration) ease-in-out infinite,
      workout-trail-opacity var(--workout-loop-duration) ease-in-out infinite;
  }

  .workout-button:enabled .workout-trail-sweep {
    animation: workout-trail-reveal var(--workout-loop-duration) ease-in-out
      infinite;
  }

  .workout-button:enabled .workout-star-glow {
    will-change: opacity;
    animation: workout-star-glow var(--workout-loop-duration) ease-in-out
      infinite;
  }

  .workout-button:enabled .workout-text-reflection::after {
    /* The highlights move a fraction of a pixel per step. */
    animation: workout-text-ripple 4.5s steps(80) infinite alternate;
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

@keyframes workout-trail-reveal {
  from,
  20%,
  86%,
  to {
    transform: rotate(0deg);
  }

  53% {
    transform: rotate(calc(54deg * var(--sweep-direction)));
  }
}

@keyframes workout-trail-opacity {
  from,
  20%,
  86%,
  to {
    opacity: 0;
  }

  21.5%,
  84.5% {
    opacity: 1;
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

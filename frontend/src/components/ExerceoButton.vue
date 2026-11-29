<template>
  <button
    type="button"
    class="workout-button group text-gold-400 relative block aspect-square w-full max-w-100 rounded-full disabled:cursor-default"
    :disabled="spell !== null"
    :aria-label="`${label} ${hint}`"
    @click="$emit('cast')"
  >
    <span
      aria-hidden="true"
      class="workout-decoration border-gold-500 group-disabled:border-gold-500/45 pointer-events-none absolute inset-0 overflow-hidden rounded-full border-3 motion-safe:transition-colors motion-safe:duration-500"
    >
      <img
        :src="exerceoMark"
        alt=""
        class="absolute top-1/2 left-1/2 w-9/10 -translate-1/2 opacity-25"
      />
    </span>
    <Transition name="workout-copy">
      <span
        :key="messageId"
        aria-hidden="true"
        class="pointer-events-none absolute inset-8 flex flex-col items-center justify-center gap-1 text-center"
        :class="spell ? 'opacity-75' : 'opacity-100'"
      >
        <span
          class="font-display text-shadow-ebony-950 text-[clamp(2rem,12vw,3.75rem)] leading-none text-shadow-md"
        >
          {{ label }}
        </span>
        <span
          class="text-vanilla-100 text-shadow-ebony-950 text-sm text-shadow-md"
        >
          {{ hint }}
        </span>
      </span>
    </Transition>
  </button>
  <span class="sr-only" role="status">{{
    spell ? `${label} ${hint}` : ''
  }}</span>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import { useFluent } from 'fluent-vue';
import exerceoMark from '@/assets/exerceo-mark.png';

const props = defineProps<{
  spell: string | null;
}>();
defineEmits<{
  cast: [];
}>();

const { $t, $ta } = useFluent();
const messageId = computed(() => props.spell ?? 'exerceo-button');
const label = computed(() => $t(messageId.value));
const hint = computed(() => $ta(messageId.value).hint);
</script>

<style scoped>
@media (prefers-reduced-motion: no-preference) {
  .workout-copy-enter-active {
    animation: workout-copy-pop 520ms cubic-bezier(0.2, 0.75, 0.3, 1) backwards;
  }

  .workout-copy-leave-active {
    transition:
      opacity 140ms ease-out,
      scale 140ms ease-out;
  }

  .workout-copy-leave-to {
    opacity: 0;
    scale: 0.97;
  }

  .workout-button:disabled:has(.workout-copy-enter-active) .workout-decoration {
    animation: workout-decoration-pop 520ms cubic-bezier(0.2, 0.75, 0.3, 1);
  }
}

@media (prefers-reduced-motion: reduce) {
  .workout-copy-leave-active {
    display: none;
  }
}

@keyframes workout-copy-pop {
  0%,
  12% {
    opacity: 0;
    scale: 0.9;
  }

  58% {
    opacity: 1;
    scale: 1.06;
  }
}

@keyframes workout-decoration-pop {
  44% {
    scale: 1.025;
    box-shadow:
      0 0 1.5rem color-mix(in srgb, var(--color-gold-400) 35%, transparent),
      inset 0 0 1rem color-mix(in srgb, var(--color-gold-400) 18%, transparent);
  }
}
</style>

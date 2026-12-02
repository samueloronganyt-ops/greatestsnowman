import * as THREE from 'three';
import { SNOWMAN_CONFIG } from './SnowmanConfig.js';

/** Distance-synchronised gait clock and eased state blending for one rig. */
export class SnowmanAnimator {
  constructor() {
    this.phase = 0;
    this.idleSeconds = 0;
    this.current = 'IDLE';
    this.previous = 'IDLE';
    this.changedAt = 0;
    this.filteredSpeed = 0;
    this.gaitState = 'IDLE';
    this.stepProgress = 0;
    this.landingCount = 0;
  }

  advance(dt, distance, variantConfig, speed) {
    const safeDt = Math.max(0, Math.min(dt, 0.05));
    const rawSpeed = Number.isFinite(speed) ? Math.max(0, speed) : 0;
    const filter = 1 - Math.exp(-safeDt / SNOWMAN_CONFIG.animation.speedFilterSeconds);
    this.filteredSpeed += (rawSpeed - this.filteredSpeed) * filter;

    const thresholds = SNOWMAN_CONFIG.animation;
    if (this.gaitState === 'RUN') {
      if (this.filteredSpeed < thresholds.runExitSpeed) this.gaitState = this.filteredSpeed < thresholds.walkExitSpeed ? 'IDLE' : 'WALK';
    } else if (this.gaitState === 'WALK') {
      if (this.filteredSpeed >= thresholds.runEnterSpeed) this.gaitState = 'RUN';
      else if (this.filteredSpeed < thresholds.walkExitSpeed) this.gaitState = 'IDLE';
    } else if (this.filteredSpeed >= thresholds.runEnterSpeed) this.gaitState = 'RUN';
    else if (this.filteredSpeed >= thresholds.walkEnterSpeed) this.gaitState = 'WALK';

    const moving = distance > 0 && this.gaitState !== 'IDLE';
    if (moving) {
      this.idleSeconds = 0;
      const requestedStep = variantConfig.hitboxHeight * (this.gaitState === 'RUN'
        ? variantConfig.runStepLengthHs : variantConfig.walkStepLengthHs);
      // Keep a run at or below the configured cycle rate even at high speed.
      const minimumStep = this.gaitState === 'RUN'
        ? rawSpeed / thresholds.runFrequencyLimit : 0;
      const stepLength = Math.max(0.1, requestedStep, minimumStep);
      const previousProgress = this.stepProgress;
      const progress = distance / stepLength;
      this.stepProgress += progress;
      this.landingCount += Math.floor(this.stepProgress * 2) - Math.floor(previousProgress * 2);
      this.phase = (this.phase + progress * Math.PI * 2) % (Math.PI * 2);
    } else this.idleSeconds += safeDt;
    return this.phase;
  }

  transition(next, now) {
    if (this.current === next) return;
    this.previous = this.current;
    this.current = next;
    this.changedAt = now;
  }

  blend(now) {
    const duration = SNOWMAN_CONFIG.animation.crossFadeSeconds * 1000;
    const progress = THREE.MathUtils.clamp((now - this.changedAt) / duration, 0, 1);
    return progress * progress * (3 - 2 * progress);
  }
}

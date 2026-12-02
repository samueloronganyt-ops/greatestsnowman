import * as THREE from 'three';

const DEBRIS_LIMIT = 60;
const BREAK_SECONDS = 1.5;
const MELT_SECONDS = 2;
const MELT_BALL_COLOR = 0xdff1ff;
const MELT_ACCESSORY_COLOR = 0xbfd8ee;
const MELT_STEAM_COLOR = 0xf4fbff;
const DEBRIS_FALLBACK_COLOR = 0xeaf4f8;

export function resetVisual(player, respawning = false) {
  if (!player?.group) return;
  for (const saved of player.visualBaseline || []) {
    const { node, parent } = saved;
    if (node.parent !== parent) parent.add(node);
    node.position.copy(saved.position);
    node.quaternion.copy(saved.quaternion);
    node.scale.copy(saved.scale);
    node.visible = saved.visible;
    node.castShadow = saved.castShadow;
    node.receiveShadow = saved.receiveShadow;
    for (const state of saved.materials || []) {
      const material = state?.material;
      if (!material) continue;
      material.opacity = state.opacity;
      material.transparent = state.transparent;
      material.depthWrite = state.depthWrite;
      if (state.color && material.color?.copy) material.color.copy(state.color);
    }
  }
  player.group.visible = true;
  player.group.scale.setScalar(1);
  player.group.rotation.x = 0;
  player.group.rotation.z = 0;
  if (Number.isFinite(player.yaw)) player.group.rotation.y = player.yaw;
  if (respawning && player.target) player.group.position.set(player.target.x, player.target.y || 0, player.target.z);
  player.knockedOut = false;
  player.visualLifecycle = respawning ? 'RESPAWNING' : 'ALIVE';
  player.deathStartedAt = 0;
  player.respawnStartedAt = respawning ? performance.now() : 0;
  if (player.animator) Object.assign(player.animator, { phase: 0, idleSeconds: 0, current: 'IDLE', previous: 'IDLE',
    changedAt: performance.now(), filteredSpeed: 0, gaitState: 'IDLE', stepProgress: 0, landingCount: 0 });
  player.animationDeltaAccumulator = 0;
  player.animationTravelAccumulator = 0;
  player.lastLandingCount = 0;
  player.lastFootprintLandingCount = 0;
  player.hitStartedAt = 0;
  if (player.pose) Object.assign(player.pose, { leanX: 0, leanZ: 0, bodyY: 1, bodyX: 1, bodyZ: 1,
    lift: 0, gaitLift: 0, headX: 0, headY: 0, hatZ: 0, scarfZ: 0, armX: 0, armZ: 0, twist: 0 });
  if (player.poseTarget) Object.assign(player.poseTarget, player.pose);
  if (player.poseFrom) Object.assign(player.poseFrom, player.pose);
  player.group.updateMatrixWorld(true);
}

/** Small, pooled break/melt effects detached from the live snowman rig. */
export class KnockoutFx {
  constructor(scene) {
    this.scene = scene;
    this.pool = [];
    this.active = [];
    this.allocated = 0;
    this.fallbackMaterials = new Map();
    this.steamGeometry = new THREE.SphereGeometry(0.11, 5, 4);
    this.steamMaterial = new THREE.MeshBasicMaterial({ color: MELT_STEAM_COLOR, transparent: true, opacity: 0.35 });
    this.steamSource = new THREE.Mesh(this.steamGeometry, this.steamMaterial);
  }

  play(model, { critical = false, hitDir = { x: 0, z: 1 }, low = false, groundY = 0 } = {}) {
    model.group.updateMatrixWorld(true);
    const center = model.group.getWorldPosition(new THREE.Vector3());
    let hitX = Number(hitDir?.x), hitZ = Number(hitDir?.z);
    const hitLength = Math.hypot(hitX, hitZ);
    if (!Number.isFinite(hitLength) || hitLength < 1e-6) {
      const angle = Math.random() * Math.PI * 2;
      hitX = Math.cos(angle); hitZ = Math.sin(angle);
    } else { hitX /= hitLength; hitZ /= hitLength; }
    const body = model.parts || [];
    const accessories = critical
      ? [model.hatPivot, model.nose]
      : [model.hatPivot, model.scarf, ...(model.detailMeshes || []), model.nose,
        ...(model.buttons || []), ...(model.arms || []).map(arm => arm.mesh)];
    const sources = new Set(body);
    if (low && !critical) {
      if (model.hatPivot) sources.add(model.hatPivot);
    } else {
      for (const root of accessories) root?.traverse?.(object => { if (object.isMesh) sources.add(object); });
      for (const root of accessories) if (root?.isMesh) sources.add(root);
    }
    if (low && !critical) {
      for (const root of accessories) if (root === model.hatPivot) root.traverse(object => { if (object.isMesh) sources.add(object); });
    }

    let count = 0;
    for (const source of sources) {
      if (!source?.isMesh || !source.geometry) continue;
      const fallbackColor = critical
        ? (body.includes(source) ? MELT_BALL_COLOR : MELT_ACCESSORY_COLOR) : null;
      const piece = this.#take(source, fallbackColor);
      if (!piece) break;
      const { position, quaternion, scale } = piece.mesh;
      source.matrixWorld.decompose(position, quaternion, scale);
      piece.mesh.visible = true;
      piece.mesh.castShadow = false;
      piece.mesh.receiveShadow = false;
      piece.age = 0;
      piece.life = critical ? MELT_SECONDS : BREAK_SECONDS;
      piece.mode = critical ? (body.includes(source) ? 'melt' : 'rest') : 'break';
      piece.groundY = groundY;
      piece.originY = position.y;
      piece.material.opacity = 1;
      piece.velocity.set(0, 0, 0);
      piece.spin.set(0, 0, 0);

      if (critical) {
        if (body.includes(source)) {
          const index = body.indexOf(source) - 1;
          position.set(center.x + index * 0.25, groundY + 0.16, center.z + index * 0.08);
          scale.y *= 0.22;
        } else {
          position.set(center.x + (source === model.nose ? 0.28 : 0), groundY + 0.3, center.z);
        }
      } else {
        const side = position.x - center.x;
        piece.velocity.set(-hitX * 1.2 + side * 0.32 + (Math.random() - 0.5) * 1.5,
          body.indexOf(source) === 2 ? 4.2 : 1.2 + Math.random() * 2.5,
          -hitZ * 1.2 + (Math.random() - 0.5) * 1.5);
        piece.spin.set((Math.random() - 0.5) * 9, (Math.random() - 0.5) * 9, (Math.random() - 0.5) * 9);
      }
      piece.startScale.copy(scale);
      count++;
    }

    if (critical && !low) {
      for (let i = 0; i < 3 && this.active.length < DEBRIS_LIMIT; i++) {
        const steam = this.#take(this.steamSource, MELT_STEAM_COLOR);
        if (!steam) break;
        steam.mode = 'steam'; steam.age = 0; steam.life = MELT_SECONDS; steam.groundY = groundY;
        steam.mesh.position.set(center.x + (Math.random() - 0.5) * 0.8, groundY + 0.4, center.z + (Math.random() - 0.5) * 0.5);
        steam.mesh.quaternion.identity(); steam.mesh.scale.setScalar(0.6 + Math.random() * 0.5);
        steam.material.opacity = 0.35; steam.velocity.set((Math.random() - 0.5) * 0.35, 0.45 + Math.random() * 0.3, 0);
        steam.startScale.copy(steam.mesh.scale); count++;
      }
    }
    return count;
  }

  update(dt, now) {
    for (let index = this.active.length - 1; index >= 0; index--) {
      const piece = this.active[index];
      piece.age += dt;
      const progress = Math.min(1, piece.age / piece.life);
      const mesh = piece.mesh;
      if (piece.mode === 'break') {
        piece.velocity.y -= 7.5 * dt;
        mesh.position.addScaledVector(piece.velocity, dt);
        if (mesh.position.y < piece.groundY + 0.08) {
          mesh.position.y = piece.groundY + 0.08;
          piece.velocity.y = Math.abs(piece.velocity.y) * 0.38;
          piece.velocity.x *= 0.72; piece.velocity.z *= 0.72;
          if (piece.velocity.y < 0.7) piece.velocity.y = 0;
        }
        mesh.rotation.x += piece.spin.x * dt; mesh.rotation.y += piece.spin.y * dt; mesh.rotation.z += piece.spin.z * dt;
        const fade = THREE.MathUtils.clamp((progress - 0.58) / 0.42, 0, 1);
        piece.material.opacity = 1 - fade;
        mesh.scale.copy(piece.startScale).multiplyScalar(1 - fade * 0.42);
      } else if (piece.mode === 'melt') {
        mesh.position.y = piece.groundY + 0.15 + Math.sin(progress * Math.PI) * 0.035;
        mesh.scale.copy(piece.startScale); mesh.scale.y *= 0.22 + Math.min(1, progress * 4) * 0.08;
        piece.material.opacity = 1 - Math.max(0, (progress - 0.66) / 0.34);
      } else if (piece.mode === 'rest') {
        piece.material.opacity = 1 - Math.max(0, (progress - 0.66) / 0.34);
        mesh.position.y = piece.groundY + 0.3;
      } else {
        mesh.position.addScaledVector(piece.velocity, dt);
        piece.material.opacity = 0.35 * (1 - progress);
        mesh.scale.copy(piece.startScale).multiplyScalar(1 + progress * 0.65);
      }
      if (piece.age >= piece.life) this.#release(index, piece);
    }
  }

  #take(source, fallbackColor = null) {
    let piece = this.pool.pop();
    let sourceMaterial;
    if (fallbackColor !== null) {
      sourceMaterial = this.fallbackMaterials.get(fallbackColor);
      if (!sourceMaterial) {
        sourceMaterial = new THREE.MeshStandardMaterial({ color: fallbackColor, roughness: 0.9 });
        this.fallbackMaterials.set(fallbackColor, sourceMaterial);
      }
    } else {
      const materials = Array.isArray(source.material) ? source.material : [source.material];
      sourceMaterial = materials.find(material => material?.isMaterial && material.color?.isColor
        && typeof material.clone === 'function');
      if (!sourceMaterial) {
        sourceMaterial = this.fallbackMaterials.get(DEBRIS_FALLBACK_COLOR);
        if (!sourceMaterial) {
          sourceMaterial = new THREE.MeshStandardMaterial({ color: DEBRIS_FALLBACK_COLOR, roughness: 0.9 });
          this.fallbackMaterials.set(DEBRIS_FALLBACK_COLOR, sourceMaterial);
        }
      }
    }
    if (!piece) {
      if (this.allocated >= DEBRIS_LIMIT) return null;
      const material = sourceMaterial.clone();
      piece = { mesh: new THREE.Mesh(source.geometry, material), material, age: 0, life: 0,
        mode: 'break', groundY: 0, originY: 0, startScale: new THREE.Vector3(),
        velocity: new THREE.Vector3(), spin: new THREE.Vector3() };
      this.allocated++;
    }
    piece.mesh.geometry = source.geometry;
    if (!sourceMaterial?.isMaterial) return null;
    piece.material.copy(sourceMaterial);
    piece.material.transparent = true;
    piece.material.depthWrite = false;
    piece.mesh.visible = true;
    this.scene.add(piece.mesh);
    this.active.push(piece);
    return piece;
  }

  #release(index, piece) {
    this.scene.remove(piece.mesh);
    piece.mesh.visible = false;
    piece.material.opacity = 1;
    this.active.splice(index, 1);
    this.pool.push(piece);
  }

  releaseSince(activeCount) {
    for (let index = this.active.length - 1; index >= activeCount; index--) this.#release(index, this.active[index]);
  }

  get activeCount() { return this.active.length; }
}

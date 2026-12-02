import assert from 'node:assert/strict';
import test from 'node:test';
import * as THREE from 'three';
import { KnockoutFx, resetVisual } from '../src/KnockoutFx.js';

test('critical melt tolerates rig parts without material colors and restores the rig', () => {
  const scene = new THREE.Scene();
  const group = new THREE.Group();
  const geometry = new THREE.SphereGeometry(0.5, 6, 4);
  const parts = [0, 1, 2].map(index => {
    const material = index === 1 ? new THREE.MeshStandardMaterial({ color: '#ffffff' }) : undefined;
    if (material) material.color = undefined;
    const mesh = new THREE.Mesh(geometry, material);
    mesh.material = material;
    mesh.position.y = index + 1;
    group.add(mesh);
    return mesh;
  });
  scene.add(group);
  const visualBaseline = parts.map(node => ({ node, parent: group, position: node.position.clone(),
    quaternion: node.quaternion.clone(), scale: node.scale.clone(), visible: node.visible,
    castShadow: node.castShadow, receiveShadow: node.receiveShadow,
    materials: node.material ? [{ material: node.material, opacity: node.material.opacity,
      transparent: node.material.transparent, depthWrite: node.material.depthWrite, color: undefined }] : [] }));
  const player = { group, parts, visualBaseline, target: new THREE.Vector3(2, 0, 3), yaw: 0.4 };
  const fx = new KnockoutFx(scene);

  assert.doesNotThrow(() => fx.play(player, { critical: true, hitDir: { x: 0, z: 1 } }));
  assert.ok(fx.activeCount > 0);
  group.visible = false;
  group.scale.setScalar(0.4);
  parts[0].position.set(99, 99, 99);
  fx.update(2.1, 2100);
  resetVisual(player, true);

  assert.equal(fx.activeCount, 0);
  assert.equal(group.visible, true);
  assert.deepEqual(group.scale.toArray(), [1, 1, 1]);
  assert.deepEqual(group.position.toArray(), [2, 0, 3]);
  assert.deepEqual(parts[0].position.toArray(), [0, 1, 0]);
});

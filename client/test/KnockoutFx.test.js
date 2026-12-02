import assert from 'node:assert/strict';
import test from 'node:test';
import * as THREE from 'three';
import { KnockoutFx, resetVisual } from '../src/KnockoutFx.js';

test('knockout debris is pooled and rig visuals reset across repeated respawns', () => {
  const scene = new THREE.Scene();
  const group = new THREE.Group();
  const geometry = new THREE.SphereGeometry(0.5, 6, 4);
  const material = new THREE.MeshStandardMaterial({ color: '#f4fbff' });
  const parts = [0, 1, 2].map(index => {
    const mesh = new THREE.Mesh(geometry, material);
    mesh.position.y = 0.5 + index * 0.7;
    group.add(mesh);
    return mesh;
  });
  scene.add(group);
  const visualBaseline = [];
  group.traverse(node => {
    if (!node.isMesh) return;
    visualBaseline.push({ node, parent: node.parent, position: node.position.clone(),
      quaternion: node.quaternion.clone(), scale: node.scale.clone(), visible: node.visible,
      castShadow: node.castShadow, receiveShadow: node.receiveShadow,
      materials: [{ material, opacity: material.opacity, transparent: material.transparent,
        depthWrite: material.depthWrite, color: material.color.clone() }] });
  });
  const player = { group, parts, visualBaseline, target: new THREE.Vector3(4, 0, 5), yaw: 0.7,
    pose: { leanX: 0, leanZ: 0, bodyY: 1, bodyX: 1, bodyZ: 1, lift: 0, gaitLift: 0,
      headX: 0, headY: 0, hatZ: 0, scarfZ: 0, armX: 0, armZ: 0, twist: 0 } };
  const originalPositions = parts.map(mesh => mesh.position.clone());
  const fx = new KnockoutFx(scene);

  for (let cycle = 0; cycle < 20; cycle++) {
    group.visible = false;
    group.scale.setScalar(0.7);
    parts[0].position.x = 10 + cycle;
    material.opacity = 0.2;
    const count = fx.play(player, { hitDir: { x: Number.NaN, z: 0 } });
    assert.equal(count, 3, 'finite fallback direction still creates the three base pieces');
    fx.update(2.1, cycle * 100);
    assert.equal(fx.activeCount, 0);
    resetVisual(player, true);

    assert.equal(group.visible, true);
    assert.deepEqual(group.scale.toArray(), [1, 1, 1]);
    assert.deepEqual(group.position.toArray(), [4, 0, 5]);
    assert.equal(material.opacity, 1);
    parts.forEach((mesh, index) => assert.deepEqual(mesh.position.toArray(), originalPositions[index].toArray()));
  }

  assert.equal(fx.activeCount, 0);
  assert.equal(fx.allocated, 3, 'debris meshes are reused instead of accumulated');
  assert.equal(fx.pool.length, 3);
  assert.ok(fx.allocated <= 60);
});

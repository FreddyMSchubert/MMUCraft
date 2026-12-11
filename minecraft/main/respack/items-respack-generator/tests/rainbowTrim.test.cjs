/* global __dirname */
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const sharp = require('sharp');

const main = path.resolve(__dirname, '../../..');
const packs = path.join(main, 'respack/packs');
const material = JSON.parse(
	fs.readFileSync(
		path.join(main, 'mod/src/main/resources/data/mainmod/trim_material/rainbow.json'),
	),
);

test('rainbow trim marker stays unique in entity textures', async () => {
	const [namespace, paletteId] = material.palette_id.split(':');
	const palette = path.join(
		packs,
		'general-pack/assets',
		namespace,
		'textures/palettes',
		`${paletteId}.png`,
	);
	const { data, info } = await sharp(palette)
		.ensureAlpha()
		.raw()
		.toBuffer({ resolveWithObject: true });
	assert.equal(info.width, 8);
	assert.equal(info.height, 1);
	for (let i = 0; i < 8; i++) {
		assert.deepEqual([...data.subarray(i * 4, i * 4 + 4)], [251, i * 4, 243, 255]);
	}

	const shader = fs.readFileSync(
		path.join(packs, 'general-pack/assets/minecraft/shaders/core/entity.fsh'),
		'utf8',
	);
	assert.match(shader, /color\.r - 251\.0 \/ 255\.0/);
	assert.match(shader, /color\.b - 243\.0 \/ 255\.0/);

	for (const pack of ['general-pack', 'VanillaTweaks_r150800_MC26.4.x']) {
		const assets = path.join(packs, pack, 'assets');
		for (const file of fs.readdirSync(assets, { recursive: true })) {
			if (!/[/\\]textures[/\\]entity[/\\].*\.png$/.test(file)) continue;
			const { data: pixels } = await sharp(path.join(assets, file))
				.ensureAlpha()
				.raw()
				.toBuffer({ resolveWithObject: true });
			for (let i = 0; i < pixels.length; i += 4) {
				assert.ok(
					!(
						pixels[i + 3] &&
						pixels[i] === 251 &&
						pixels[i + 2] === 243 &&
						pixels[i + 1] <= 28
					),
					file,
				);
			}
		}
	}
});

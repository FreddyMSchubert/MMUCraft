const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs/promises');
const os = require('node:os');
const path = require('node:path');
const sharp = require('sharp');
const { discoverItems } = require('../dist/discovery/discoverItems');
const { generateResourcePack } = require('../dist/generation/resourcePackGenerator');
const generatorDir = path.dirname(require.resolve('../package.json'));

test('equipment variants use authored minified textures mirrored beside base textures', async (t) => {
	const tempDir = await fs.realpath(os.tmpdir());
	const root = await fs.realpath(await fs.mkdtemp(path.join(tempDir, 'armor-appearance-')));
	assert.equal(path.dirname(root).toLowerCase(), tempDir.toLowerCase());
	t.after(() => fs.rm(root, { recursive: true, force: true }));
	const sourceDir = path.resolve(generatorDir, '../../data/data/items/charm/equipped');
	const items = await discoverItems(sourceDir);
	const armorAssetsDir = root;
	for (const layer of ['humanoid', 'humanoid_leggings']) {
		const target = path.join(armorAssetsDir, 'vanilla_armor_assets', layer);
		await fs.mkdir(target, { recursive: true });
		await fs.copyFile(
			path.join(generatorDir, 'vanilla_armor_assets', layer, 'enderite.png'),
			path.join(target, 'enderite.png'),
		);
	}
	const outputDir = path.join(root, 'pack');
	const options = {
		sourceDir,
		armorAssetsDir,
		outputDir,
		namespace: 'mmu_pack',
		packDescription: 'test',
	};
	const charm = items.find((item) => item.type === 'charm' && item.equipmentSlot === 'chest');
	assert.ok(charm);
	const normalAsset = charm.equippableAssetId.replace(/__charm$/, '__diamond');
	let summary = await generateResourcePack(items, options);
	assert.equal(summary.skippedItems, 0);
	await fs.access(path.join(outputDir, 'assets/mmu_pack/equipment', `${normalAsset}.json`));
	const equipment = path.join(outputDir, 'assets/mmu_pack/equipment');
	const wingsLayer = [{ texture: 'minecraft:elytra', use_player_texture: true }];
	for (const asset of ['wings__charm', 'wings__diamond']) {
		const wings = JSON.parse(await fs.readFile(path.join(equipment, `${asset}.json`)));
		assert.deepEqual(wings.layers.wings, wingsLayer);
	}
	const trimDirectory = path.join(outputDir, 'assets/minecraft/textures/trims/entity/wings');
	const trimFiles = await fs.readdir(trimDirectory);
	assert.equal(trimFiles.length, 18);
	assert.ok(trimFiles.includes('silence.png'));
	for (const file of trimFiles) {
		const mask = await sharp(path.join(trimDirectory, file))
			.extractChannel('alpha')
			.raw()
			.toBuffer();
		assert.ok(
			mask.every((alpha) => alpha === 0),
			`${file} must be fully transparent`,
		);
	}
	for (const layer of ['humanoid', 'humanoid_leggings']) {
		await fs.access(
			path.join(
				outputDir,
				'assets/mmu_pack/textures/entity/equipment',
				layer,
				'enderite.png',
			),
		);
	}
	await assert.rejects(
		fs.access(path.join(outputDir, 'assets/mmu_pack/equipment/armor_minified__diamond.json')),
	);

	const authored = path.join(armorAssetsDir, 'minified_armor_assets');
	const materials = [
		'chainmail',
		'leather',
		'iron',
		'gold',
		'diamond',
		'netherite',
		'enderite',
		'copper',
	];
	for (const layer of ['humanoid', 'humanoid_leggings']) {
		await fs.mkdir(path.join(authored, layer), { recursive: true });
		for (const name of [...materials, 'leather_overlay']) {
			const source = path.join(generatorDir, 'vanilla_armor_assets', layer, `${name}.png`);
			await fs.copyFile(source, path.join(authored, layer, `${name}.png`));
		}
	}
	summary = await generateResourcePack(items, options);
	assert.equal(summary.skippedItems, 0);
	const minifiedWings = JSON.parse(
		await fs.readFile(path.join(equipment, 'wings__diamond__minified.json')),
	);
	assert.deepEqual(minifiedWings.layers.wings, wingsLayer);
	for (const material of materials) {
		const bare = JSON.parse(
			await fs.readFile(path.join(equipment, `armor_minified__${material}.json`)),
		);
		for (const layer of ['humanoid', 'humanoid_leggings']) {
			assert.equal(bare.layers[layer][0].texture, `mmu_pack:armor_minified/${material}`);
			await fs.access(
				path.join(
					outputDir,
					'assets/mmu_pack/textures/entity/equipment',
					layer,
					'armor_minified',
					`${material}.png`,
				),
			);
		}
		const asset = charm.equippableAssetId.replace(/__charm$/, `__${material}__minified`);
		const charmed = JSON.parse(await fs.readFile(path.join(equipment, `${asset}.json`)));
		assert.equal(charmed.layers.humanoid[0].texture, `mmu_pack:armor_minified/${material}`);
		assert.equal(charmed.layers.humanoid.at(-1).texture, `mmu_pack:${charm.equippableAssetId}`);
	}
	const leather = JSON.parse(
		await fs.readFile(path.join(equipment, 'armor_minified__leather.json')),
	);
	assert.ok(leather.layers.humanoid[0].dyeable);
	assert.equal(leather.layers.humanoid[1].texture, 'mmu_pack:armor_minified/leather_overlay');
	const turtle = JSON.parse(
		await fs.readFile(path.join(equipment, 'armor_minified__turtle_scute.json')),
	);
	assert.deepEqual(turtle.layers.humanoid, [{ texture: 'minecraft:turtle_scute' }]);
	assert.deepEqual(turtle.layers.humanoid_baby, turtle.layers.humanoid);
	assert.equal(turtle.layers.humanoid_leggings, undefined);
	await assert.rejects(
		fs.access(
			path.join(
				outputDir,
				'assets/mmu_pack/textures/entity/equipment/humanoid/armor_minified/turtle_scute.png',
			),
		),
	);
	await fs.copyFile(
		path.join(generatorDir, 'vanilla_armor_assets/humanoid/turtle_scute.png'),
		path.join(authored, 'humanoid/turtle_scute.png'),
	);
	summary = await generateResourcePack(items, options);
	assert.equal(summary.skippedItems, 0);
	const minifiedTurtle = JSON.parse(
		await fs.readFile(path.join(equipment, 'armor_minified__turtle_scute.json')),
	);
	assert.deepEqual(minifiedTurtle.layers.humanoid, [
		{ texture: 'mmu_pack:armor_minified/turtle_scute' },
	]);
	await fs.access(
		path.join(
			outputDir,
			'assets/mmu_pack/textures/entity/equipment/humanoid/armor_minified/turtle_scute.png',
		),
	);
	await fs.access(
		path.join(
			outputDir,
			'assets/mmu_pack/textures/entity/equipment/humanoid/armor_minified/iron.png',
		),
	);
});

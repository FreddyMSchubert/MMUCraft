const assert = require('node:assert/strict');
const { test } = require('node:test');
const path = require('node:path');

process.env.DATABASE_URL = ':memory:';
process.env.DATABASE_MIGRATIONS_PATH = path.resolve(__dirname, '../services/api/drizzle');

const {
	DatabaseService,
	performanceSettings,
} = require('../services/api/dist/database/database.service');
const {
	PerformanceSettingsService,
} = require('../services/api/dist/performance/performance-settings.service');

test('performance settings start at server defaults and push saved values', async () => {
	const database = new DatabaseService();
	const pushes = [];
	let reachable = true;
	const settings = new PerformanceSettingsService(database, {
		gameplay: async (method, snapshot) => {
			pushes.push({ method, snapshot });
			if (!reachable) throw new Error('Minecraft is offline');
			return { applied: true };
		},
	});
	try {
		assert.deepEqual(
			Object.fromEntries(
				settings.getSnapshot().settings.map(({ key, value }) => [key, value]),
			),
			{
				elytra_speed_bps: 20,
				minecart_speed_bps: 20,
				view_distance_chunks: 6,
				simulation_distance_chunks: 4,
			},
		);
		const result = await settings.set('elytra_speed_bps', 32.5);
		assert.equal(result.minecraftSynced, true);
		assert.equal(pushes[0].method, 'ApplyPerformanceSettings');
		assert.equal(
			pushes[0].snapshot.settings.find(({ key }) => key === 'elytra_speed_bps').value,
			32.5,
		);
		assert.deepEqual(database.connection.select().from(performanceSettings).all(), [
			{ key: 'elytra_speed_bps', value: 32.5 },
		]);
		await settings.set('simulation_distance_chunks', 8);
		assert.equal(
			pushes[1].snapshot.settings.find(({ key }) => key === 'elytra_speed_bps').value,
			32.5,
		);
		assert.equal(
			pushes[1].snapshot.settings.find(({ key }) => key === 'simulation_distance_chunks')
				.value,
			8,
		);
		await assert.rejects(settings.set('minecart_speed_bps', 12.5));
		await assert.rejects(settings.set('view_distance_chunks', 33));
		await assert.rejects(settings.set('elytra_speed_bps', 0));
		await assert.rejects(settings.set('unknown', 10));
		reachable = false;
		assert.equal((await settings.set('view_distance_chunks', 10)).minecraftSynced, false);
		assert.equal(
			settings.getSnapshot().settings.find(({ key }) => key === 'view_distance_chunks').value,
			10,
		);
		reachable = true;
		assert.equal((await settings.set('view_distance_chunks', 12)).minecraftSynced, true);
	} finally {
		settings.onModuleDestroy();
		database.onModuleDestroy();
	}
});

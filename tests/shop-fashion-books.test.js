const assert = require('node:assert/strict');
const { test } = require('node:test');
const path = require('node:path');
const { eq } = require('../services/api/node_modules/drizzle-orm');

process.env.DATABASE_URL = ':memory:';
process.env.DATABASE_MIGRATIONS_PATH = path.resolve(__dirname, '../services/api/drizzle');

const {
	DatabaseService,
	featureToggles,
	shopUnlocks,
	users,
} = require('../services/api/dist/database/database.service');
const { FeatureTogglesService } = require('../services/api/dist/toggles/feature-toggles.service');
const { ShopUnlocksService } = require('../services/api/dist/gameplay/shop/shop-unlocks.service');

test('fashion books boost the last enabled drop without reducing its existing chance', () => {
	const database = new DatabaseService();
	const toggles = new FeatureTogglesService(database, {
		gameplay: async () => ({ applied: true }),
	});
	try {
		for (const key of ['welcoming', 'soaring']) {
			database.connection
				.update(featureToggles)
				.set({ enabled: 1 })
				.where(eq(featureToggles.key, key))
				.run();
		}
		assert.equal(toggles.latestEnabledDropId(), 'soaring');
		database.connection
			.update(featureToggles)
			.set({ enabled: 1 })
			.where(eq(featureToggles.key, 'cold'))
			.run();
		assert.equal(toggles.latestEnabledDropId(), 'cold');

		database.connection
			.insert(users)
			.values({
				email: 'fashion@example.test',
				minecraft_uuid: '1'.repeat(32),
				minecraft_username: 'FashionTester',
				whitelisted_at_unix_ms: 0,
				rules_accepted_at_unix_ms: 0,
				created_at_unix_ms: 0,
			})
			.run();
		const user = database.connection.select().from(users).get();
		let items = [];
		const unlocks = new ShopUnlocksService(
			database,
			{ resolveAndRefresh: () => user },
			{ load: () => ({ items }) },
			null,
			toggles,
		);
		const cosmetic = (id, drop, unlockWeight) => ({
			id,
			drop,
			gameplayToggle: drop,
			unlockWeight,
			type: 'cosmetic',
			title: id,
			rarity: 'common',
		});
		const countLatest = (trials) => {
			let latest = 0;
			for (let index = 0; index < trials; index++) {
				const result = unlocks.unlockNextForMinecraftPlayer(
					'1'.repeat(32),
					'FashionTester',
					'cosmetic',
					'charm-fashion-book',
				);
				assert.equal(result.unlocked, true);
				if (result.unlocked_id.startsWith('new-')) latest++;
				database.connection.delete(shopUnlocks).run();
			}
			return latest;
		};

		items = [
			cosmetic('new-one', 'cold', 1),
			cosmetic('new-two', 'cold', 1),
			cosmetic('old', 'welcoming', 9),
		];
		assert.ok(countLatest(400) >= 140);
		items = [cosmetic('new-one', 'cold', 9), cosmetic('old', 'welcoming', 1)];
		assert.ok(countLatest(400) >= 320);

		database.connection
			.insert(shopUnlocks)
			.values({
				user_id: user.id,
				item_id: 'new-one',
				unlock_type: 'cosmetic',
				unlocked_at_unix_ms: 0,
				source: 'test',
			})
			.run();
		assert.equal(
			unlocks.unlockNextForMinecraftPlayer(
				'1'.repeat(32),
				'FashionTester',
				'cosmetic',
				'charm-fashion-book',
			).unlocked_id,
			'old',
		);
	} finally {
		toggles.onModuleDestroy();
		database.onModuleDestroy();
	}
});

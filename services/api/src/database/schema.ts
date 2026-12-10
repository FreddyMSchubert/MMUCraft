import { sql } from 'drizzle-orm';
import {
	check,
	index,
	integer,
	primaryKey,
	real,
	sqliteTable,
	text,
	uniqueIndex,
	type AnySQLiteColumn,
} from 'drizzle-orm/sqlite-core';

export const users = sqliteTable(
	'users',
	{
		id: integer('id').primaryKey({ autoIncrement: true }),
		email: text('email').notNull(),
		minecraft_uuid: text('minecraft_uuid'),
		minecraft_username: text('minecraft_username').notNull(),
		responsible_user_id: integer('responsible_user_id').references(
			(): AnySQLiteColumn => users.id,
		),
		is_member: integer('is_member').notNull().default(0),
		is_committee: integer('is_committee').notNull().default(0),
		is_super_admin: integer('is_super_admin').notNull().default(0),
		whitelisted_at_unix_ms: integer('whitelisted_at_unix_ms').notNull(),
		rules_accepted_at_unix_ms: integer('rules_accepted_at_unix_ms').notNull(),
		created_at_unix_ms: integer('created_at_unix_ms').notNull(),
	},
	(table) => [
		uniqueIndex('users_email_unique').on(table.email),
		uniqueIndex('users_minecraft_uuid_unique').on(table.minecraft_uuid),
		uniqueIndex('users_minecraft_username_unique').on(table.minecraft_username),
		check('users_is_member_check', sql`${table.is_member} in (0, 1)`),
		check('users_is_committee_check', sql`${table.is_committee} in (0, 1)`),
		check('users_is_super_admin_check', sql`${table.is_super_admin} in (0, 1)`),
	],
);

export const sessions = sqliteTable(
	'sessions',
	{
		id: text('id').primaryKey(),
		user_id: integer('user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		token_hash: text('token_hash').notNull(),
		expires_at_unix_ms: integer('expires_at_unix_ms').notNull(),
		created_at_unix_ms: integer('created_at_unix_ms').notNull(),
	},
	(table) => [
		uniqueIndex('sessions_token_hash_unique').on(table.token_hash),
		index('sessions_token_hash_idx').on(table.token_hash),
	],
);

export const externalMembershipPurchases = sqliteTable('external_membership_purchases', {
	user_id: integer('user_id')
		.primaryKey()
		.references(() => users.id, { onDelete: 'cascade' }),
	started_at_unix_ms: integer('started_at_unix_ms').notNull(),
});

export const emailSendEvents = sqliteTable(
	'email_send_events',
	{
		id: text('id').primaryKey(),
		email_hash: text('email_hash').notNull(),
		ip_hash: text('ip_hash').notNull(),
		sent_at_unix_ms: integer('sent_at_unix_ms').notNull(),
	},
	(table) => [
		index('email_send_events_email_time_idx').on(table.email_hash, table.sent_at_unix_ms),
		index('email_send_events_ip_time_idx').on(table.ip_hash, table.sent_at_unix_ms),
		index('email_send_events_time_idx').on(table.sent_at_unix_ms),
	],
);

export const emailWhitelist = sqliteTable('email_whitelist', {
	email: text('email').primaryKey(),
	added_by_user_id: integer('added_by_user_id')
		.notNull()
		.references(() => users.id),
	responsible_user_id: integer('responsible_user_id').references(() => users.id),
	created_at_unix_ms: integer('created_at_unix_ms').notNull(),
});

export const pendingMemberships = sqliteTable('pending_memberships', {
	email: text('email').primaryKey(),
	created_at_unix_ms: integer('created_at_unix_ms').notNull(),
});

export const playerProfiles = sqliteTable('player_profiles', {
	user_id: integer('user_id')
		.primaryKey()
		.references(() => users.id, { onDelete: 'cascade' }),
	preferred_name: text('preferred_name').notNull().default(''),
	pronouns: text('pronouns').notNull().default(''),
	course_year: text('course_year').notNull().default(''),
	discord_username: text('discord_username').notNull().default(''),
	base_x: integer('base_x'),
	base_y: integer('base_y'),
	base_z: integer('base_z'),
	bio: text('bio').notNull().default(''),
	color_hex: text('color_hex'),
	custom_emojis_json: text('emoji_override_json'),
	show_death_counter: integer('show_death_counter').notNull().default(1),
	show_nickname_in_nametag: integer('show_nickname_in_nametag').notNull().default(1),
	show_pronouns_in_nametag: integer('show_pronouns_in_nametag').notNull().default(1),
	show_ducks_in_nametag: integer('show_ducks_in_nametag').notNull().default(0),
	big_boss_opt_out: integer('big_boss_opt_out').notNull().default(0),
	updated_at_unix_ms: integer('updated_at_unix_ms').notNull(),
});

export const bigBossState = sqliteTable('big_boss_state', {
	id: integer('id').primaryKey(),
	holder_username: text('holder_username'),
	reign_started_at_unix_ms: integer('reign_started_at_unix_ms'),
	acquired_by_kill: integer('acquired_by_kill').notNull().default(0),
	activity_day: text('activity_day').notNull(),
	activity_ms: integer('activity_ms').notNull().default(0),
	last_sample_at_unix_ms: integer('last_sample_at_unix_ms'),
	last_dimension: text('last_dimension'),
	last_x: integer('last_x'),
	last_y: integer('last_y'),
	last_z: integer('last_z'),
	last_in_claim: integer('last_in_claim').notNull().default(0),
});

export const bigBossTransitions = sqliteTable('big_boss_transitions', {
	id: integer('id').primaryKey({ autoIncrement: true }),
	event_id: text('event_id').unique(),
	at_unix_ms: integer('at_unix_ms').notNull(),
	previous_username: text('previous_username'),
	next_username: text('next_username'),
	reason: text('reason').notNull(),
	detail: text('detail').notNull().default(''),
	admin_user_id: integer('admin_user_id').references(() => users.id),
});

export const bigBossProgress = sqliteTable('big_boss_progress', {
	minecraft_username: text('minecraft_username').primaryKey(),
	qualifying_ms: integer('qualifying_ms').notNull().default(0),
	win_count: integer('win_count').notNull().default(0),
	stopped_after_win: integer('stopped_after_win').notNull().default(0),
	last_held_at_unix_ms: integer('last_held_at_unix_ms').notNull().default(0),
});

export const bigBossSessions = sqliteTable('big_boss_sessions', {
	id: text('id').primaryKey(),
	reign_started_at_unix_ms: integer('reign_started_at_unix_ms').notNull(),
	minecraft_username: text('minecraft_username').notNull(),
	qualifying_ms: integer('qualifying_ms').notNull().default(0),
	online_ms: integer('online_ms').notNull().default(0),
});

export const claims = sqliteTable(
	'claims',
	{
		id: text('id').primaryKey(),
		owner_user_id: integer('owner_user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		dimension: text('dimension').notNull(),
		chunk_x: integer('chunk_x').notNull(),
		chunk_z: integer('chunk_z').notNull(),
		chunk_x_end: integer('chunk_x_end').notNull().default(0),
		chunk_z_end: integer('chunk_z_end').notNull().default(0),
		claim_name: text('claim_name').notNull().default('My claim'),
		color_hex: text('color_hex'),
		is_server: integer('is_server').notNull().default(0),
		outsider_permissions: integer('outsider_permissions').notNull().default(0),
		created_at_unix_ms: integer('created_at_unix_ms').notNull(),
	},
	(table) => [
		uniqueIndex('claims_dimension_chunk_unique').on(
			table.dimension,
			table.chunk_x,
			table.chunk_z,
		),
		index('claims_owner_user_id_idx').on(table.owner_user_id),
		check('claims_is_server_check', sql`${table.is_server} in (0, 1)`),
	],
);

export const claimMembers = sqliteTable(
	'claim_members',
	{
		claim_id: text('claim_id')
			.notNull()
			.references(() => claims.id, { onDelete: 'cascade' }),
		user_id: integer('user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		added_at_unix_ms: integer('added_at_unix_ms').notNull(),
	},
	(table) => [
		primaryKey({ columns: [table.claim_id, table.user_id] }),
		index('claim_members_user_id_idx').on(table.user_id),
	],
);

export const playerStats = sqliteTable('player_stats', {
	user_id: integer('user_id')
		.primaryKey()
		.references(() => users.id, { onDelete: 'cascade' }),
	stats_json: text('stats_json').notNull(),
	updated_at_unix_ms: integer('updated_at_unix_ms').notNull(),
});

export const duckAwards = sqliteTable(
	'duck_awards',
	{
		user_id: integer('user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		duck_id: integer('duck_id').notNull(),
		awarded_at_unix_ms: integer('awarded_at_unix_ms').notNull(),
		free_delivered_at_unix_ms: integer('free_delivered_at_unix_ms'),
	},
	(table) => [
		primaryKey({ columns: [table.user_id, table.duck_id] }),
		index('duck_awards_user_id_idx').on(table.user_id),
		check('duck_awards_duck_id_check', sql`${table.duck_id} between 1 and 13`),
	],
);

export const duckCommitteeKills = sqliteTable(
	'duck_committee_kills',
	{
		killer_user_id: integer('killer_user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		victim_user_id: integer('victim_user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		killed_at_unix_ms: integer('killed_at_unix_ms').notNull(),
	},
	(table) => [primaryKey({ columns: [table.killer_user_id, table.victim_user_id] })],
);

export const duckNotes = sqliteTable('duck_notes', {
	user_id: integer('user_id')
		.primaryKey()
		.references(() => users.id, { onDelete: 'cascade' }),
	note: text('note').notNull().default(''),
	updated_at_unix_ms: integer('updated_at_unix_ms').notNull(),
});

export const playerMoneyEvents = sqliteTable(
	'player_money_events',
	{
		id: text('id').primaryKey(),
		user_id: integer('user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		direction: text('direction').notNull(),
		source: text('source').notNull(),
		amount_dabloons: integer('amount_dabloons').notNull(),
		balance_dabloons: integer('balance_dabloons'),
		created_at_unix_ms: integer('created_at_unix_ms').notNull(),
	},
	(table) => [index('player_money_events_user_id_idx').on(table.user_id)],
);

export const fishCatches = sqliteTable(
	'fish_catches',
	{
		user_id: integer('user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		fish_id: text('fish_id').notNull(),
		first_length_cm: real('first_length_cm').notNull(),
		first_caught_at_unix_ms: integer('first_caught_at_unix_ms').notNull(),
		smallest_length_cm: real('smallest_length_cm').notNull(),
		smallest_caught_at_unix_ms: integer('smallest_caught_at_unix_ms').notNull(),
		largest_length_cm: real('largest_length_cm').notNull(),
		largest_caught_at_unix_ms: integer('largest_caught_at_unix_ms').notNull(),
	},
	(table) => [
		primaryKey({ columns: [table.user_id, table.fish_id] }),
		index('fish_catches_fish_id_idx').on(table.fish_id),
	],
);

export const knowledgeUnlocks = sqliteTable(
	'knowledge_unlocks',
	{
		user_id: integer('user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		knowledge_id: text('knowledge_id').notNull(),
		unlocked_at_unix_ms: integer('unlocked_at_unix_ms').notNull(),
		source: text('source').notNull(),
	},
	(table) => [
		primaryKey({ columns: [table.user_id, table.knowledge_id] }),
		index('knowledge_unlocks_user_id_idx').on(table.user_id),
	],
);

export const knowledgeReads = sqliteTable(
	'knowledge_reads',
	{
		user_id: integer('user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		knowledge_id: text('knowledge_id').notNull(),
		read_at_unix_ms: integer('read_at_unix_ms').notNull(),
	},
	(table) => [
		primaryKey({ columns: [table.user_id, table.knowledge_id] }),
		index('knowledge_reads_user_id_idx').on(table.user_id),
	],
);

export const shopUnlocks = sqliteTable(
	'shop_unlocks',
	{
		user_id: integer('user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		item_id: text('item_id').notNull(),
		unlock_type: text('unlock_type').notNull(),
		unlocked_at_unix_ms: integer('unlocked_at_unix_ms').notNull(),
		source: text('source').notNull(),
	},
	(table) => [
		primaryKey({ columns: [table.user_id, table.item_id] }),
		index('shop_unlocks_user_id_idx').on(table.user_id),
	],
);

export const limitedShopPurchases = sqliteTable(
	'limited_shop_purchases',
	{
		user_id: integer('user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		item_id: text('item_id').notNull(),
		period_key: text('period_key').notNull(),
		slot: integer('slot').notNull(),
		purchased_at_unix_ms: integer('purchased_at_unix_ms').notNull(),
	},
	(table) => [
		primaryKey({ columns: [table.user_id, table.item_id, table.period_key, table.slot] }),
		index('limited_shop_purchases_user_period_idx').on(table.user_id, table.period_key),
	],
);

export const dailyClaims = sqliteTable(
	'daily_claims',
	{
		user_id: integer('user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		task_id: text('task_id').notNull(),
		period_key: text('period_key').notNull(),
		claimed_at_unix_ms: integer('claimed_at_unix_ms').notNull(),
	},
	(table) => [
		primaryKey({ columns: [table.user_id, table.task_id, table.period_key] }),
		index('daily_claims_user_id_idx').on(table.user_id),
	],
);

export const dailyAdvancementTargets = sqliteTable(
	'daily_advancement_targets',
	{
		user_id: integer('user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		period_key: text('period_key').notNull(),
		advancement_id: text('advancement_id').notNull(),
		title: text('title').notNull(),
		description: text('description').notNull().default(''),
		tab_title: text('tab_title').notNull(),
		icon_item: text('icon_item').notNull(),
		base_reward_dabloons: integer('base_reward_dabloons').notNull(),
		bonus_reward_dabloons: integer('bonus_reward_dabloons').notNull(),
		selected_at_unix_ms: integer('selected_at_unix_ms').notNull(),
	},
	(table) => [
		primaryKey({ columns: [table.user_id, table.period_key] }),
		index('daily_advancement_targets_user_id_idx').on(table.user_id),
	],
);

export const playerBans = sqliteTable(
	'player_bans',
	{
		user_id: integer('user_id')
			.primaryKey()
			.references(() => users.id, { onDelete: 'cascade' }),
		banned_by_user_id: integer('banned_by_user_id')
			.notNull()
			.references(() => users.id),
		expires_at_unix_ms: integer('expires_at_unix_ms'),
		created_at_unix_ms: integer('created_at_unix_ms').notNull(),
	},
	(table) => [
		check(
			'player_bans_expiry_check',
			sql`${table.expires_at_unix_ms} is null or ${table.expires_at_unix_ms} > ${table.created_at_unix_ms}`,
		),
	],
);

export const dailyTasks = sqliteTable(
	'daily_tasks',
	{
		user_id: integer('user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		period_key: text('period_key').notNull(),
		slot: integer('slot').notNull(),
		task_id: text('task_id').notNull(),
		task_json: text('task_json').notNull(),
		updated_at_unix_ms: integer('updated_at_unix_ms').notNull(),
	},
	(table) => [
		primaryKey({ columns: [table.user_id, table.period_key, table.slot] }),
		uniqueIndex('daily_tasks_user_period_task_unique').on(
			table.user_id,
			table.period_key,
			table.task_id,
		),
		index('daily_tasks_period_key_idx').on(table.period_key),
	],
);

export const giftCodes = sqliteTable(
	'gift_codes',
	{
		code: text('code').primaryKey(),
		amount_dabloons: integer('amount_dabloons').notNull(),
		redemption_mode: text('redemption_mode', { enum: ['single', 'per_user'] })
			.notNull()
			.default('single'),
		members_only: integer('members_only').notNull().default(0),
		expires_at_unix_ms: integer('expires_at_unix_ms'),
		created_by_user_id: integer('created_by_user_id')
			.notNull()
			.references(() => users.id),
		created_at_unix_ms: integer('created_at_unix_ms').notNull(),
		redeemed_by_user_id: integer('redeemed_by_user_id').references(() => users.id),
		redeemed_at_unix_ms: integer('redeemed_at_unix_ms'),
	},
	(table) => [
		check('gift_codes_amount_check', sql`${table.amount_dabloons} > 0`),
		check(
			'gift_codes_redemption_mode_check',
			sql`${table.redemption_mode} in ('single', 'per_user')`,
		),
		check('gift_codes_members_only_check', sql`${table.members_only} in (0, 1)`),
		check(
			'gift_codes_redeemed_pair_check',
			sql`(${table.redeemed_by_user_id} is null and ${table.redeemed_at_unix_ms} is null) or (${table.redeemed_by_user_id} is not null and ${table.redeemed_at_unix_ms} is not null)`,
		),
	],
);

export const giftCodeRedemptions = sqliteTable(
	'gift_code_redemptions',
	{
		code: text('code')
			.notNull()
			.references(() => giftCodes.code, { onDelete: 'cascade' }),
		user_id: integer('user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		redeemed_at_unix_ms: integer('redeemed_at_unix_ms').notNull(),
	},
	(table) => [
		primaryKey({ columns: [table.code, table.user_id] }),
		index('gift_code_redemptions_code_idx').on(table.code),
	],
);

export const referralLinks = sqliteTable(
	'referral_links',
	{
		code: text('code').primaryKey(),
		referrer_user_id: integer('referrer_user_id')
			.notNull()
			.references(() => users.id),
		created_at_unix_ms: integer('created_at_unix_ms').notNull(),
		referred_user_id: integer('referred_user_id')
			.unique()
			.references(() => users.id),
		joined_at_unix_ms: integer('joined_at_unix_ms'),
		join_reward_dabloons: integer('join_reward_dabloons').notNull().default(0),
		membership_reward_dabloons: integer('membership_reward_dabloons').notNull().default(0),
	},
	(table) => [index('referral_links_referrer_idx').on(table.referrer_user_id)],
);

export const commandLogs = sqliteTable(
	'command_logs',
	{
		id: integer('id').primaryKey({ autoIncrement: true }),
		command: text('command').notNull(),
		source: text('source').notNull(),
		actor_name: text('actor_name').notNull(),
		user_id: integer('user_id').references(() => users.id, { onDelete: 'set null' }),
		is_operator: integer('is_operator'),
		succeeded: integer('succeeded'),
		result: integer('result'),
		created_at_unix_ms: integer('created_at_unix_ms').notNull(),
	},
	(table) => [
		index('command_logs_created_at_idx').on(table.created_at_unix_ms),
		index('command_logs_user_id_created_at_idx').on(table.user_id, table.created_at_unix_ms),
		check(
			'command_logs_source_check',
			sql`${table.source} in ('minecraft', 'waiting-room', 'surprising-saturday', 'proxy', 'discord')`,
		),
		check('command_logs_is_operator_check', sql`${table.is_operator} in (0, 1)`),
	],
);

export const dabloonInteractions = sqliteTable(
	'dabloon_interactions',
	{
		id: integer('id').primaryKey({ autoIncrement: true }),
		action: text('action').notNull(),
		item_kind: text('item_kind').notNull(),
		item_id: text('item_id').notNull(),
		item_count: integer('item_count').notNull(),
		amount_dabloons: integer('amount_dabloons').notNull(),
		actor_name: text('actor_name').notNull(),
		minecraft_uuid: text('minecraft_uuid'),
		user_id: integer('user_id').references(() => users.id, { onDelete: 'set null' }),
		context: text('context').notNull(),
		dimension: text('dimension').notNull(),
		x: integer('x').notNull(),
		y: integer('y').notNull(),
		z: integer('z').notNull(),
		balance_before: integer('balance_before'),
		balance_after: integer('balance_after'),
		created_at_unix_ms: integer('created_at_unix_ms').notNull(),
	},
	(table) => [
		index('dabloon_interactions_time_idx').on(table.created_at_unix_ms),
		index('dabloon_interactions_user_time_idx').on(table.user_id, table.created_at_unix_ms),
		index('dabloon_interactions_action_time_idx').on(table.action, table.created_at_unix_ms),
	],
);

export const signinAttemptLogs = sqliteTable(
	'signin_attempt_logs',
	{
		id: integer('id').primaryKey({ autoIncrement: true }),
		email: text('email'),
		journey: text('journey', { enum: ['signin', 'signup'] }).notNull(),
		event: text('event', {
			enum: [
				'email_send',
				'email_resend',
				'email_code_input',
				'minecraft_username_input',
				'minecraft_code_input',
				'rules_accept',
			],
		}).notNull(),
		succeeded: integer('succeeded'),
		detail: text('detail'),
		created_at_unix_ms: integer('created_at_unix_ms').notNull(),
	},
	(table) => [
		index('signin_attempt_logs_created_at_idx').on(table.created_at_unix_ms),
		index('signin_attempt_logs_email_created_at_idx').on(table.email, table.created_at_unix_ms),
		check('signin_attempt_logs_journey_check', sql`${table.journey} in ('signin', 'signup')`),
		check(
			'signin_attempt_logs_event_check',
			sql`${table.event} in ('email_send', 'email_resend', 'email_code_input', 'minecraft_username_input', 'minecraft_code_input', 'rules_accept')`,
		),
		check('signin_attempt_logs_succeeded_check', sql`${table.succeeded} in (0, 1)`),
	],
);

export const countdowns = sqliteTable(
	'countdowns',
	{
		id: integer('id').primaryKey({ autoIncrement: true }),
		heading: text('heading').notNull(),
		description: text('description').notNull(),
		heading_color: text('heading_color').notNull(),
		description_color: text('description_color').notNull(),
		background_color: text('background_color').notNull(),
		background_alpha: integer('background_alpha').notNull(),
		background_image_url: text('background_image_url'),
		target_at_unix_ms: integer('target_at_unix_ms').notNull(),
		visible_until_unix_ms: integer('visible_until_unix_ms').notNull(),
		position: integer('position').notNull(),
	},
	(table) => [
		index('countdowns_visible_until_idx').on(table.visible_until_unix_ms),
		check('countdowns_position_check', sql`${table.position} >= 0`),
		check(
			'countdowns_background_alpha_check',
			sql`${table.background_alpha} between 0 and 100`,
		),
	],
);

export const announcements = sqliteTable(
	'announcements',
	{
		id: integer('id').primaryKey({ autoIncrement: true }),
		text: text('text').notNull(),
		link_url: text('link_url'),
		starts_at_unix_ms: integer('starts_at_unix_ms').notNull(),
		ends_at_unix_ms: integer('ends_at_unix_ms').notNull(),
		position: integer('position').notNull(),
		created_at_unix_ms: integer('created_at_unix_ms').notNull(),
	},
	(table) => [
		index('announcements_window_idx').on(table.starts_at_unix_ms, table.ends_at_unix_ms),
		check(
			'announcements_window_check',
			sql`${table.ends_at_unix_ms} > ${table.starts_at_unix_ms}`,
		),
		check('announcements_position_check', sql`${table.position} >= 0`),
	],
);

export const announcementReads = sqliteTable(
	'announcement_reads',
	{
		announcement_id: integer('announcement_id')
			.notNull()
			.references(() => announcements.id, { onDelete: 'cascade' }),
		minecraft_uuid: text('minecraft_uuid').notNull(),
		read_at_unix_ms: integer('read_at_unix_ms').notNull(),
	},
	(table) => [
		primaryKey({ columns: [table.announcement_id, table.minecraft_uuid] }),
		index('announcement_reads_player_idx').on(table.minecraft_uuid),
	],
);

export const featureToggles = sqliteTable(
	'feature_toggles',
	{
		key: text('key').primaryKey(),
		enabled: integer('enabled').notNull().default(0),
	},
	(table) => [check('feature_toggles_enabled_check', sql`${table.enabled} in (0, 1)`)],
);

export const performanceSettings = sqliteTable('performance_settings', {
	key: text('key').primaryKey(),
	value: real('value').notNull(),
});

export const launchSettings = sqliteTable(
	'launch_settings',
	{
		id: integer('id').primaryKey(),
		launch_at_unix_ms: integer('launch_at_unix_ms').notNull(),
	},
	(table) => [check('launch_settings_singleton_check', sql`${table.id} = 1`)],
);

export const velocitySettings = sqliteTable(
	'velocity_settings',
	{
		id: integer('id').primaryKey(),
		maintenance_mode: integer('maintenance_mode').notNull().default(0),
		event_override: integer('event_override'),
	},
	(table) => [
		check('velocity_settings_singleton_check', sql`${table.id} = 1`),
		check('velocity_settings_maintenance_check', sql`${table.maintenance_mode} in (0, 1)`),
		check('velocity_settings_event_override_check', sql`${table.event_override} in (0, 1)`),
	],
);

export const velocityServers = sqliteTable(
	'velocity_servers',
	{
		id: integer('id').primaryKey({ autoIncrement: true }),
		name: text('name').notNull(),
		address: text('address').notNull(),
		is_default: integer('is_default').notNull().default(0),
		max_players: integer('max_players').notNull().default(42),
	},
	(table) => [
		uniqueIndex('velocity_servers_name_unique').on(table.name),
		uniqueIndex('velocity_servers_address_unique').on(table.address),
		index('velocity_servers_default_idx').on(table.is_default),
		check('velocity_servers_default_check', sql`${table.is_default} in (0, 1)`),
		check('velocity_servers_max_players_check', sql`${table.max_players} between 0 and 99`),
	],
);

export const velocityPlayerServers = sqliteTable(
	'velocity_player_servers',
	{
		player_uuid: text('player_uuid').primaryKey(),
		preferred_server: text('preferred_server').notNull(),
		last_connected_server: text('last_connected_server'),
		event_choice_id: integer('event_choice_id'),
	},
	(table) => [
		check(
			'velocity_player_servers_preferred_check',
			sql`${table.preferred_server} in ('main', 'surprising-saturday')`,
		),
		check(
			'velocity_player_servers_last_check',
			sql`${table.last_connected_server} in ('main', 'surprising-saturday')`,
		),
	],
);

export const velocitySchedules = sqliteTable(
	'velocity_schedules',
	{
		id: integer('id').primaryKey({ autoIncrement: true }),
		name: text('name').notNull(),
		server_id: integer('server_id')
			.notNull()
			.references(() => velocityServers.id),
		starts_at_unix_ms: integer('starts_at_unix_ms').notNull(),
		ends_at_unix_ms: integer('ends_at_unix_ms').notNull(),
	},
	(table) => [
		index('velocity_schedules_window_idx').on(table.starts_at_unix_ms, table.ends_at_unix_ms),
		index('velocity_schedules_server_id_idx').on(table.server_id),
		check(
			'velocity_schedules_window_check',
			sql`${table.ends_at_unix_ms} > ${table.starts_at_unix_ms}`,
		),
	],
);

export const surprisingSaturdayEvents = sqliteTable(
	'surprising_saturday_events',
	{
		id: integer('id').primaryKey({ autoIncrement: true }),
		title: text('title').notNull(),
		pre_description: text('pre_description').notNull().default(''),
		short_description: text('short_description').notNull().default(''),
		description: text('description').notNull(),
		starts_at_unix_ms: integer('starts_at_unix_ms').notNull(),
		ends_at_unix_ms: integer('ends_at_unix_ms').notNull(),
		criteria_type: text('criteria_type').notNull(),
		criteria_json: text('criteria_json').notNull(),
		rewards_json: text('rewards_json')
			.notNull()
			.default(
				'{"first":0,"second":0,"third":0,"fourth":0,"fifth":0,"participation":0,"participationMinItems":1}',
			),
	},
	(table) => [
		index('surprising_saturday_events_window_idx').on(
			table.starts_at_unix_ms,
			table.ends_at_unix_ms,
		),
		check(
			'surprising_saturday_events_window_check',
			sql`${table.ends_at_unix_ms} > ${table.starts_at_unix_ms}`,
		),
	],
);

export const surprisingSaturdayCompletions = sqliteTable(
	'surprising_saturday_completions',
	{
		event_id: integer('event_id')
			.notNull()
			.references(() => surprisingSaturdayEvents.id),
		player_uuid: text('player_uuid').notNull(),
		item_id: text('item_id').notNull(),
		completed_at_unix_ms: integer('completed_at_unix_ms').notNull(),
	},
	(table) => [primaryKey({ columns: [table.event_id, table.player_uuid, table.item_id] })],
);

export const surprisingSaturdayParticipants = sqliteTable(
	'surprising_saturday_participants',
	{
		event_id: integer('event_id')
			.notNull()
			.references(() => surprisingSaturdayEvents.id),
		player_uuid: text('player_uuid').notNull(),
		joined_at_unix_ms: integer('joined_at_unix_ms').notNull(),
	},
	(table) => [primaryKey({ columns: [table.event_id, table.player_uuid] })],
);

export const buildEvents = sqliteTable(
	'build_events',
	{
		id: integer('id').primaryKey({ autoIncrement: true }),
		title: text('title').notNull(),
		short_description: text('short_description').notNull().default(''),
		description: text('description').notNull(),
		starts_at_unix_ms: integer('starts_at_unix_ms').notNull(),
		build_ends_at_unix_ms: integer('build_ends_at_unix_ms').notNull(),
		voting_starts_at_unix_ms: integer('voting_starts_at_unix_ms').notNull(),
		voting_ends_at_unix_ms: integer('voting_ends_at_unix_ms').notNull(),
		warp_ends_at_unix_ms: integer('warp_ends_at_unix_ms').notNull(),
		min_team_size: integer('min_team_size').notNull(),
		max_team_size: integer('max_team_size').notNull(),
		categories_json: text('categories_json').notNull(),
		results_revealed: integer('results_revealed').notNull().default(0),
	},
	(table) => [
		index('build_events_starts_idx').on(table.starts_at_unix_ms),
		check(
			'build_events_dates_check',
			sql`${table.starts_at_unix_ms} < ${table.build_ends_at_unix_ms} and ${table.build_ends_at_unix_ms} <= ${table.voting_starts_at_unix_ms} and ${table.voting_starts_at_unix_ms} < ${table.voting_ends_at_unix_ms} and ${table.voting_ends_at_unix_ms} <= ${table.warp_ends_at_unix_ms}`,
		),
		check(
			'build_events_team_size_check',
			sql`${table.min_team_size} >= 1 and ${table.min_team_size} <= ${table.max_team_size}`,
		),
	],
);

export const buildSubmissions = sqliteTable(
	'build_submissions',
	{
		id: integer('id').primaryKey({ autoIncrement: true }),
		event_id: integer('event_id')
			.notNull()
			.references(() => buildEvents.id, { onDelete: 'cascade' }),
		title: text('title').notNull(),
		description: text('description').notNull(),
		images_json: text('images_json').notNull(),
		post_voting_warp_enabled: integer('post_voting_warp_enabled').notNull().default(0),
		public_rank_hidden: integer('public_rank_hidden').notNull().default(0),
		dimension: text('dimension').notNull(),
		block_x: integer('block_x').notNull(),
		block_y: integer('block_y').notNull(),
		block_z: integer('block_z').notNull(),
		yaw: real('yaw').notNull().default(0),
		pitch: real('pitch').notNull().default(0),
		min_chunk_x: integer('min_chunk_x').notNull(),
		max_chunk_x: integer('max_chunk_x').notNull(),
		min_chunk_z: integer('min_chunk_z').notNull(),
		max_chunk_z: integer('max_chunk_z').notNull(),
	},
	(table) => [index('build_submissions_event_idx').on(table.event_id)],
);

export const buildSubmissionMembers = sqliteTable(
	'build_submission_members',
	{
		event_id: integer('event_id')
			.notNull()
			.references(() => buildEvents.id, { onDelete: 'cascade' }),
		submission_id: integer('submission_id')
			.notNull()
			.references(() => buildSubmissions.id, { onDelete: 'cascade' }),
		user_id: integer('user_id')
			.notNull()
			.references(() => users.id),
	},
	(table) => [
		primaryKey({ columns: [table.event_id, table.user_id] }),
		index('build_submission_members_submission_idx').on(table.submission_id),
	],
);

export const buildVotes = sqliteTable(
	'build_votes',
	{
		submission_id: integer('submission_id')
			.notNull()
			.references(() => buildSubmissions.id, { onDelete: 'cascade' }),
		voter_user_id: integer('voter_user_id')
			.notNull()
			.references(() => users.id),
		scores_json: text('scores_json').notNull(),
		cast_at_unix_ms: integer('cast_at_unix_ms').notNull(),
		excluded: integer('excluded').notNull().default(0),
	},
	(table) => [primaryKey({ columns: [table.submission_id, table.voter_user_id] })],
);

export const buildVoterExclusions = sqliteTable(
	'build_voter_exclusions',
	{
		event_id: integer('event_id')
			.notNull()
			.references(() => buildEvents.id, { onDelete: 'cascade' }),
		voter_user_id: integer('voter_user_id')
			.notNull()
			.references(() => users.id),
	},
	(table) => [primaryKey({ columns: [table.event_id, table.voter_user_id] })],
);

export const buildVisits = sqliteTable('build_visits', {
	user_id: integer('user_id')
		.primaryKey()
		.references(() => users.id, { onDelete: 'cascade' }),
	submission_id: integer('submission_id')
		.notNull()
		.references(() => buildSubmissions.id, { onDelete: 'cascade' }),
	origin_dimension: text('origin_dimension').notNull(),
	origin_x: real('origin_x').notNull(),
	origin_y: real('origin_y').notNull(),
	origin_z: real('origin_z').notNull(),
	origin_yaw: real('origin_yaw').notNull(),
	origin_pitch: real('origin_pitch').notNull(),
});

export const adventLayouts = sqliteTable('advent_layouts', {
	id: integer('id').primaryKey(),
	revision: integer('revision').notNull(),
	layout_json: text('layout_json').notNull(),
});

export const adventClaims = sqliteTable(
	'advent_claims',
	{
		user_id: integer('user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		year: integer('year').notNull(),
		day: integer('day').notNull(),
		claim_id: text('claim_id').notNull(),
		status: text('status').notNull(),
		amount_dabloons: integer('amount_dabloons').notNull(),
		streak_rate_after: integer('streak_rate_after').notNull(),
		created_at_unix_ms: integer('created_at_unix_ms').notNull(),
	},
	(table) => [
		primaryKey({ columns: [table.user_id, table.year, table.day] }),
		uniqueIndex('advent_claim_id_unique').on(table.claim_id),
	],
);

export const adventStreakClaims = sqliteTable(
	'advent_streak_claims',
	{
		user_id: integer('user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		year: integer('year').notNull(),
		day: integer('day').notNull(),
		claim_id: text('claim_id').notNull(),
		status: text('status').notNull(),
		amount_dabloons: integer('amount_dabloons').notNull(),
		streak_rate_after: integer('streak_rate_after').notNull(),
		created_at_unix_ms: integer('created_at_unix_ms').notNull(),
	},
	(table) => [
		primaryKey({ columns: [table.user_id, table.year, table.day] }),
		uniqueIndex('advent_streak_claim_id_unique').on(table.claim_id),
	],
);

export const adventSecrets = sqliteTable(
	'advent_secrets',
	{
		year: integer('year').notNull(),
		day: integer('day').notNull(),
		x: integer('x').notNull(),
		y: integer('y').notNull(),
	},
	(table) => [primaryKey({ columns: [table.year, table.day] })],
);

export const adventSecretClaims = sqliteTable(
	'advent_secret_claims',
	{
		user_id: integer('user_id')
			.notNull()
			.references(() => users.id, { onDelete: 'cascade' }),
		year: integer('year').notNull(),
		day: integer('day').notNull(),
		claim_id: text('claim_id').notNull(),
		status: text('status').notNull(),
		created_at_unix_ms: integer('created_at_unix_ms').notNull(),
	},
	(table) => [
		primaryKey({ columns: [table.user_id, table.year, table.day] }),
		uniqueIndex('advent_secret_claim_id_unique').on(table.claim_id),
	],
);

export const christmasPresents = sqliteTable(
	'christmas_presents',
	{
		id: text('id').primaryKey(),
		sender_user_id: integer('sender_user_id')
			.notNull()
			.references(() => users.id),
		recipient_user_id: integer('recipient_user_id').references(() => users.id),
		anonymous: integer('anonymous').notNull().default(0),
		title: text('title'),
		body: text('body'),
		color: text('color').notNull().default('red'),
		item_data: text('item_data'),
		item_name: text('item_name'),
		item_count: integer('item_count'),
		status: text('status').notNull().default('draft'),
		admin_reason: text('admin_reason'),
		created_at_unix_ms: integer('created_at_unix_ms').notNull(),
		sent_at_unix_ms: integer('sent_at_unix_ms'),
		opened_at_unix_ms: integer('opened_at_unix_ms'),
		read_at_unix_ms: integer('read_at_unix_ms'),
		claimed_at_unix_ms: integer('claimed_at_unix_ms'),
		admin_copy_at_unix_ms: integer('admin_copy_at_unix_ms'),
	},
	(table) => [
		index('christmas_presents_sender_idx').on(table.sender_user_id),
		index('christmas_presents_recipient_idx').on(table.recipient_user_id),
	],
);

export const christmasPresentSettings = sqliteTable('christmas_present_settings', {
	id: integer('id').primaryKey(),
	simulated_at_unix_ms: integer('simulated_at_unix_ms'),
});

export type UserRow = typeof users.$inferSelect;
export type SessionRow = typeof sessions.$inferSelect;
export type PlayerBanRow = typeof playerBans.$inferSelect;
export type EmailSendEventRow = typeof emailSendEvents.$inferSelect;
export type EmailWhitelistRow = typeof emailWhitelist.$inferSelect;
export type PendingMembershipRow = typeof pendingMemberships.$inferSelect;
export type PlayerProfileRow = typeof playerProfiles.$inferSelect;
export type ClaimRow = typeof claims.$inferSelect;
export type ClaimMemberRow = typeof claimMembers.$inferSelect;
export type PlayerStatsRow = typeof playerStats.$inferSelect;
export type BigBossStateRow = typeof bigBossState.$inferSelect;
export type BigBossTransitionRow = typeof bigBossTransitions.$inferSelect;
export type PlayerMoneyEventRow = typeof playerMoneyEvents.$inferSelect;
export type FishCatchRow = typeof fishCatches.$inferSelect;
export type KnowledgeUnlockRow = typeof knowledgeUnlocks.$inferSelect;
export type KnowledgeReadRow = typeof knowledgeReads.$inferSelect;
export type ShopUnlockRow = typeof shopUnlocks.$inferSelect;
export type LimitedShopPurchaseRow = typeof limitedShopPurchases.$inferSelect;
export type DailyClaimRow = typeof dailyClaims.$inferSelect;
export type DailyAdvancementTargetRow = typeof dailyAdvancementTargets.$inferSelect;
export type DailyTaskRow = typeof dailyTasks.$inferSelect;
export type GiftCodeRow = typeof giftCodes.$inferSelect;
export type CommandLogRow = typeof commandLogs.$inferSelect;
export type DabloonInteractionRow = typeof dabloonInteractions.$inferSelect;
export type SigninAttemptLogRow = typeof signinAttemptLogs.$inferSelect;
export type CountdownRow = typeof countdowns.$inferSelect;
export type AnnouncementRow = typeof announcements.$inferSelect;
export type AnnouncementReadRow = typeof announcementReads.$inferSelect;
export type FeatureToggleRow = typeof featureToggles.$inferSelect;
export type PerformanceSettingRow = typeof performanceSettings.$inferSelect;
export type LaunchSettingsRow = typeof launchSettings.$inferSelect;
export type VelocitySettingsRow = typeof velocitySettings.$inferSelect;
export type VelocityServerRow = typeof velocityServers.$inferSelect;
export type VelocityScheduleRow = typeof velocitySchedules.$inferSelect;
export type SurprisingSaturdayEventRow = typeof surprisingSaturdayEvents.$inferSelect;

export const schema = {
	christmasPresents,
	christmasPresentSettings,
	adventLayouts,
	adventClaims,
	adventStreakClaims,
	adventSecrets,
	adventSecretClaims,
	users,
	sessions,
	externalMembershipPurchases,
	playerBans,
	emailSendEvents,
	emailWhitelist,
	pendingMemberships,
	playerProfiles,
	bigBossState,
	bigBossTransitions,
	bigBossProgress,
	bigBossSessions,
	claims,
	claimMembers,
	playerStats,
	duckAwards,
	duckCommitteeKills,
	duckNotes,
	playerMoneyEvents,
	fishCatches,
	knowledgeUnlocks,
	knowledgeReads,
	shopUnlocks,
	limitedShopPurchases,
	dailyClaims,
	dailyAdvancementTargets,
	dailyTasks,
	giftCodes,
	giftCodeRedemptions,
	referralLinks,
	commandLogs,
	dabloonInteractions,
	signinAttemptLogs,
	countdowns,
	announcements,
	announcementReads,
	featureToggles,
	performanceSettings,
	launchSettings,
	velocitySettings,
	velocityServers,
	velocityPlayerServers,
	velocitySchedules,
	surprisingSaturdayEvents,
	surprisingSaturdayCompletions,
	surprisingSaturdayParticipants,
	buildEvents,
	buildSubmissions,
	buildSubmissionMembers,
	buildVotes,
	buildVoterExclusions,
	buildVisits,
};

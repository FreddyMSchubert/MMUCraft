const assert = require('node:assert/strict');
const { test } = require('node:test');
const { currentDailyPeriodKey } = require('../services/api/dist/gameplay/dailies/daily-task-rules');
const {
	filterDropGuards,
} = require('../services/api/dist/gameplay/knowledge/knowledge-drop-guards');

test('Knowledge search includes a dated section from 4 a.m. UK time', () => {
	for (const [date, before, at] of [
		['2026-12-25', '2026-12-25T03:59:59Z', '2026-12-25T04:00:00Z'],
		['2027-07-01', '2027-07-01T02:59:59Z', '2027-07-01T03:00:00Z'],
	]) {
		const markdown = `Intro\n:::date ${date}\n## Scheduled section\n:::end-date\nOutro`;
		const visibleAt = (instant) =>
			filterDropGuards(markdown, currentDailyPeriodKey(new Date(instant)), new Set());
		assert.equal(visibleAt(before), 'Intro\nOutro');
		assert.equal(visibleAt(at), 'Intro\n## Scheduled section\nOutro');
	}
});

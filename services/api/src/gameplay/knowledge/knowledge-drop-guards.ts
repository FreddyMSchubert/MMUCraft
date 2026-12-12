/** Filter scheduled sections and drop blocks before indexing Markdown. */
export function filterDropGuards(
	markdown: string,
	knowledgeDate: string,
	enabledDrops: ReadonlySet<string>,
	itemDrops: Readonly<Partial<Record<string, string | null>>> = {},
) {
	const stack: boolean[] = [];
	const dates: boolean[] = [];
	return markdown
		.split(/\r?\n/)
		.filter((line) => {
			const startDate = /^:::date(?:[ \t]+(.*))?$/.exec(line);
			if (startDate) {
				const [, value = ''] = startDate;
				const date = value.trim();
				const timestamp = Date.parse(`${date}T00:00:00Z`);
				dates.push(
					Number.isFinite(timestamp) &&
						new Date(timestamp).toISOString().slice(0, 10) === date &&
						date <= knowledgeDate,
				);
				return false;
			}
			if (/^:::end-date[ \t]*$/.test(line)) {
				dates.pop();
				return false;
			}
			const itemStart = /^:::drop-item[ \t]+([a-z0-9._-]+)[ \t]*$/.exec(line);
			if (itemStart) {
				const drop = itemDrops[itemStart[1] ?? ''];
				stack.push(drop === null || (drop !== undefined && enabledDrops.has(drop)));
				return false;
			}
			const start = /^:::drop[ \t]+([a-z0-9._-]+(?:\/[a-z0-9._-]+)*)[ \t]*$/.exec(line);
			if (start) {
				stack.push(enabledDrops.has(start[1] ?? ''));
				return false;
			}
			if (/^:::end-drop[ \t]*$/.test(line)) {
				stack.pop();
				return false;
			}
			if (/^:::drop-indicator[ \t]*$/.test(line)) return false;
			return dates.every(Boolean) && stack.every(Boolean);
		})
		.join('\n');
}

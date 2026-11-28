from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

from jsonschema import Draft202012Validator
from referencing import Registry, Resource

sys.path.insert(0, str(Path(__file__).resolve().parents[2]))
from stage_item_data import stage_data, validate_gameplay_toggle_references


ITEMS_ROOT = Path("data/data/items")
HOPPER_FILTER_GROUPS_ROOT = Path("data/data/hopper_filter_groups")
SCHEMA_ROOT = Path("data/validation/schemas/item")
ROOT_SCHEMA = SCHEMA_ROOT / "item.schema.json"
DROP_ID_SCHEMA = SCHEMA_ROOT / "components/drop-id.schema.json"
HOPPER_FILTER_GROUP_SCHEMA = Path("data/validation/schemas/hopper-filter-group.schema.json")


class ItemDataError(RuntimeError):
	pass


def load_json(path: Path):
	try:
		return json.loads(path.read_text(encoding="utf-8"))
	except json.JSONDecodeError as exc:
		raise ItemDataError(f"Invalid JSON in {path}: {exc}") from exc


def discover_item_jsons(items_root: Path) -> list[tuple[Path, Path]]:
	if not items_root.exists():
		raise ItemDataError(f"Items root does not exist: {items_root}")

	found: list[tuple[Path, Path]] = []

	for directory in sorted(p for p in items_root.rglob("*") if p.is_dir()):
		child_dirs = any(child.is_dir() for child in directory.iterdir())
		item_json = directory / "item.json"

		if child_dirs:
			if item_json.exists():
				raise ItemDataError(
					f"{directory}: a folder cannot both contain subfolders and define an item"
				)
			continue

		if not item_json.exists():
			relative = directory.relative_to(items_root).parts
			if relative[:3] in (("decoblocks", "_presents", "_open"),
			                    ("decoblocks", "_presents", "_opening")):
				continue
			raise ItemDataError(
				f"{directory}: every leaf folder under data/data/items must contain item.json"
			)

		found.append((item_json, directory.relative_to(items_root)))

	if not found:
		raise ItemDataError(f"No item folders were found under {items_root}")

	return found


def build_schema_registry(schema_root: Path) -> Registry:
	registry = Registry()

	for path in sorted(schema_root.rglob("*.json")):
		schema = load_json(path)
		schema_id = path.relative_to(schema_root).as_posix()
		declared_id = schema.get("$id")
		if declared_id is not None and declared_id != schema_id:
			raise ItemDataError(f"{path}: $id must match its path relative to {schema_root}")
		registry = registry.with_resource(schema_id, Resource.from_contents(schema))

	return registry


def format_error_path(error) -> str:
	path = "$"
	for part in error.absolute_path:
		path += f"[{part}]" if isinstance(part, int) else f".{part}"
	return path


def build_validator(schema_path: Path, registry: Registry) -> Draft202012Validator:
	schema = load_json(schema_path)
	Draft202012Validator.check_schema(schema)
	return Draft202012Validator(schema, registry=registry)


def validate_document(validator: Draft202012Validator, document_path: Path) -> None:
	document = load_json(document_path)
	errors = sorted(validator.iter_errors(document), key=lambda e: list(e.absolute_path))

	if errors:
		raise ItemDataError(
			"\n".join(f"{document_path}: {format_error_path(e)}: {e.message}" for e in errors)
		)
	if document_path.name == "item.json" and "particleEmission" in document:
		for index, emission in enumerate(document["particleEmission"]["particles"]):
			if emission["minTicks"] > emission["maxTicks"]:
				raise ItemDataError(f"{document_path}: particleEmission.particles[{index}]: minTicks exceeds maxTicks")
			if any(start > end for start, end in zip(emission["from"], emission["to"])):
				raise ItemDataError(f"{document_path}: particleEmission.particles[{index}]: from exceeds to")


def validate_hopper_filter_groups(root: Path, validator: Draft202012Validator) -> int:
	groups_root = root / HOPPER_FILTER_GROUPS_ROOT
	group_paths = sorted(groups_root.glob("**/*.json"))
	for path in group_paths:
		validate_document(validator, path)
	return len(group_paths)


def main() -> int:
	parser = argparse.ArgumentParser()
	parser.add_argument("--root", required=True, help="Path to minecraft/main")
	args = parser.parse_args()

	root = Path(args.root).resolve()
	items_root = root / ITEMS_ROOT
	schema_root = root / SCHEMA_ROOT
	root_schema = root / ROOT_SCHEMA
	hopper_filter_group_schema = root / HOPPER_FILTER_GROUP_SCHEMA

	for schema_path in (root_schema, hopper_filter_group_schema):
		if not schema_path.exists():
			raise ItemDataError(f"Schema does not exist: {schema_path}")

	try:
		validate_gameplay_toggle_references(root)
	except (OSError, ValueError, json.JSONDecodeError) as exc:
		raise ItemDataError(str(exc)) from exc

	drop_ids = sorted(drop["id"] for drop in load_json(root / "data" / "drops.json"))
	(root / DROP_ID_SCHEMA).write_text(json.dumps({
		"$schema": "https://json-schema.org/draft/2020-12/schema",
		"type": "string",
		"enum": ["", *sorted([*drop_ids, "unreleased"])],
	}, indent=2) + "\n", encoding="utf-8")
	item_jsons = discover_item_jsons(items_root)
	registry = build_schema_registry(schema_root)
	item_validator = build_validator(root_schema, registry)
	hopper_filter_group_validator = build_validator(hopper_filter_group_schema, registry)

	for item_json, _ in item_jsons:
		validate_document(item_validator, item_json)
	hopper_filter_group_count = validate_hopper_filter_groups(root, hopper_filter_group_validator)

	_, _, copied, removed = stage_data(root, validate_references=False)
	print(
		f"Validated {len(item_jsons)} item definition(s), "
		f"{hopper_filter_group_count} hopper filter group(s), and staged data "
		f"({copied} copied, {removed} removed)."
	)
	return 0


if __name__ == "__main__":
	try:
		raise SystemExit(main())
	except ItemDataError as exc:
		print(f"ITEM DATA ERROR\n{exc}", file=sys.stderr)
		raise SystemExit(1)

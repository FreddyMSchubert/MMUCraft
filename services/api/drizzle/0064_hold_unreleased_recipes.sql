INSERT INTO `feature_toggles` (`key`, `enabled`) VALUES ('unreleased', 0)
ON CONFLICT (`key`) DO NOTHING;

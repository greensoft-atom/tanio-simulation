-- Step 5e (guild-battles.md §5.2, D185): the standings of a points event go by points down, then the guild id up. An index in that
-- order lets MySQL read the first rows without sorting all the guilds of the event. For a database from before this file (it has
-- the index of 2026-12-23_contests.sql); run it once. schema.sql has it too.
ALTER TABLE contest_entry DROP KEY ix_contest_id_points, ADD KEY ix_contest_id_points (contest_id, points DESC, guild_id),
  ALGORITHM=INPLACE, LOCK=NONE;

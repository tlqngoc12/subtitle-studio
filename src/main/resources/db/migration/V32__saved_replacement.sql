-- Find / Replace with pairs saved from the chapter page, one list for every novel (spec
-- docs/superpowers/specs/2026-12-26-export-md-and-saved-replacements-design.md). Both texts are kept exactly as typed.
-- replace_text is nullable because Oracle stores an empty string (replace with nothing) as NULL; its unique key still
-- treats two rows with the same find_text, a NULL replace_text and the same match_case as duplicates.
-- Never edit this file once it has run on a real database.

CREATE SEQUENCE t_saved_replacement_seq START WITH 1 INCREMENT BY 50;

CREATE TABLE t_saved_replacement (
  id            ${bigint}                    NOT NULL,
  find_text     VARCHAR2(500 CHAR)           NOT NULL,
  replace_text  VARCHAR2(500 CHAR),
  match_case    ${int}                       NOT NULL,
  created_at    TIMESTAMP(6) WITH TIME ZONE  NOT NULL,
  CONSTRAINT t_saved_replacement_pk PRIMARY KEY (id),
  CONSTRAINT t_saved_replacement_uk UNIQUE (find_text, replace_text, match_case),
  CONSTRAINT t_saved_replacement_case_ck CHECK (match_case IN (0, 1))
);

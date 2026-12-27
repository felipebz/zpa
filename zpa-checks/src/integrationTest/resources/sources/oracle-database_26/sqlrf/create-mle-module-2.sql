-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/create-mle-module.html
CREATE OR REPLACE DIRECTORY wasm_dir AS '<server_directory>';
CREATE OR REPLACE MLE MODULE test_wasm
  LANGUAGE WASM
  USING BFILE(wasm_dir, '<wasm_file>.wasm');
-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/create-mle-module.html
CREATE OR REPLACE MLE MODULE hello_js
  LANGUAGE JAVASCRIPT AS
export function hello() {
  return 'Hello, World!';
}
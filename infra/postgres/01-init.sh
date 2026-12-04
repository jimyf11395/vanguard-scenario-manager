#!/bin/sh
# Crea las bases de datos y cuentas de aplicación según el Lineamiento de BD v1.0
# (bd_<proceso>, cuentas app_ms_<hostOrigen>_<proceso>). Solo para desarrollo local.
set -e
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" <<SQL
CREATE ROLE app_ms_local_maestroagricola LOGIN PASSWORD '${MAESTRO_DB_PASSWORD}';
CREATE ROLE app_ms_local_proyeccion LOGIN PASSWORD '${PROYECCION_DB_PASSWORD}';
CREATE ROLE app_ms_local_manoobra LOGIN PASSWORD '${MANO_OBRA_DB_PASSWORD}';
CREATE DATABASE bd_maestro_agricola_dev OWNER app_ms_local_maestroagricola;
CREATE DATABASE bd_proyeccion_dev OWNER app_ms_local_proyeccion;
CREATE DATABASE bd_mano_obra_dev OWNER app_ms_local_manoobra;
SQL

"""Cria o primeiro administrador no MySQL do Compose local."""
import getpass
import subprocess
import sys
from pathlib import Path

import bcrypt


def sql_admin(login, senha):
    if not login or len(login) > 255 or any(c.isspace() for c in login):
        raise ValueError("Informe um login válido, sem espaços.")
    if len(senha) < 12 or len(senha.encode()) > 72 or not senha.strip():
        raise ValueError("Use pelo menos 12 caracteres e no máximo 72 bytes.")
    digest = bcrypt.hashpw(senha.encode(), bcrypt.gensalt(rounds=12, prefix=b"2a"))
    return f"""
SET @login = CONVERT(0x{login.encode().hex()} USING utf8mb4);
SET @locked = GET_LOCK('dateca.primeiro_admin', 5);
SET @livre = NOT EXISTS (
    SELECT 1 FROM usuarios WHERE roles = 'ADMIN' OR login = @login
);
INSERT INTO usuarios (login, password, roles)
SELECT @login, 0x{digest.hex()}, 'ADMIN' FROM DUAL
WHERE @locked = 1 AND @livre;
SELECT ROW_COUNT();
DO RELEASE_LOCK('dateca.primeiro_admin');
"""


def executar(sql):
    resultado = subprocess.run(
        ["docker", "compose", "exec", "-T", "db", "sh", "-c",
         'MYSQL_PWD="$MYSQL_PASSWORD" exec mysql --user="$MYSQL_USER" '
         '--database="$MYSQL_DATABASE" --default-character-set=utf8mb4 -BN'],
        cwd=Path(__file__).resolve().parents[1], input=sql, text=True,
        stdout=subprocess.PIPE, check=True,
    )
    return resultado.stdout.strip()


def main():
    if not sys.stdin.isatty():
        sys.exit("Execute em um terminal interativo.")
    login = input("Login do administrador (e-mail): ").strip()
    senha = getpass.getpass("Senha (mínimo de 12 caracteres): ")
    if senha != getpass.getpass("Confirme a senha: "):
        sys.exit("As senhas não coincidem.")
    try:
        resultado = executar(sql_admin(login, senha))
    except ValueError as erro:
        sys.exit(str(erro))
    except subprocess.CalledProcessError:
        sys.exit("Falha ao executar o MySQL. Confira docker compose ps.")
    if resultado != "1":
        sys.exit("Nenhuma conta criada. Confira se já existe um administrador ou esse login.")
    print("Administrador criado. Acesse http://localhost:4201/login")


if __name__ == "__main__":
    main()

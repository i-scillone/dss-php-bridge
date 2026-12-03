@echo off
%JAVA_HOME%\bin\java.exe -Djavax.net.ssl.trustStoreType=Windows-ROOT -Djavax.net.ssl.trustStore=NUL -jar target\dss-php-bridge-1.0.0.jar %*

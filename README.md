# Gestor de propinas

Aplicación web local para registrar propinas diarias, consultar los ingresos del mes y corregir importes desde una tabla mensual. Está desarrollada con Java y Spring Boot, y utiliza SQLite para conservar los registros entre ejecuciones.

Está orientada al uso personal: se ejecuta en la computadora y se utiliza desde el navegador, sin contratar un servicio de alojamiento.

## Funcionalidades

* Registro de una propina por fecha.
* Consulta mensual con totales por bloque y total del mes.
* Edición de importes con confirmación y control de cambios concurrentes.

Los lunes no forman parte del calendario laboral. Cada bloque de la tabla reúne seis días laborables desde el primero del mes. No se permite registrar fechas futuras. Un importe de cero se distingue de un día sin cargar.

## Tecnologías

* Backend | Java 17 y Spring Boot |
* Persistencia | SQLite mediante JDBC |
* Interfaz | HTML, CSS y JavaScript |
* Construcción | Maven y Maven Wrapper |
* Pruebas | JUnit y Node.js |

## Ejecutar Gestor 
Descargar el repo, ejecutar el archivo iniciar.bat (si usas Windows), cuando termine de iniciar, abrir **http://127.0.0.1:8080**. 
Mantener la terminal abierta mientras usas la aplicación. Para detenerla, presioná **Ctrl+C**.

plugins { application }
repositories { mavenCentral() }
dependencies { implementation("org.apache.pdfbox:pdfbox:2.0.27") }
application { mainClass.set("PdfAudit") }
tasks.named<JavaExec>("run") { args("C:/Users/Xarri/Downloads/с 30.11.2026.pdf") }
tasks.register<JavaExec>("fixture") { classpath = sourceSets.main.get().runtimeClasspath; mainClass.set("GeometryFixture"); args("C:/Users/Xarri/Downloads/с 30.11.2026.pdf") }

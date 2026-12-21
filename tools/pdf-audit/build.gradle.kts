plugins { application }
repositories { mavenCentral() }
dependencies { implementation("org.apache.pdfbox:pdfbox:2.0.27") }
application { mainClass.set("PdfAudit") }
val sample = file("../../app/src/androidTest/assets/college-2026-11-30.pdf")
tasks.named<JavaExec>("run") { args(sample) }
tasks.register<JavaExec>("fixture") { classpath = sourceSets.main.get().runtimeClasspath; mainClass.set("GeometryFixture"); args(sample) }

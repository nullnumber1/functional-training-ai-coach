plugins {
  id("aifit.jvm.library")
  id("aifit.mutation")
}

dependencies { implementation(projects.core.model) }

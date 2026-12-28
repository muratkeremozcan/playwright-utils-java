package io.github.muratkeremozcan.playwrightutils.auth;

import java.net.URL;
import java.net.URLClassLoader;

/** Loads this package again, with static fields that no other test has touched. */
final class IsolatedLoader extends URLClassLoader {

  IsolatedLoader() {
    super(
        new URL[] {locationOf(AuthSession.class), locationOf(IsolatedLoader.class)},
        new ParentWithoutThePackage());
  }

  private static URL locationOf(Class<?> type) {
    return type.getProtectionDomain().getCodeSource().getLocation();
  }

  private static final class ParentWithoutThePackage extends ClassLoader {

    ParentWithoutThePackage() {
      super(AuthSession.class.getClassLoader());
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
      if (name.startsWith(AuthSession.class.getPackageName())) {
        throw new ClassNotFoundException(name);
      }
      return super.loadClass(name, resolve);
    }
  }
}

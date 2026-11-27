// 顶层构建脚本：声明各插件版本，不在子模块重复声明
plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
}

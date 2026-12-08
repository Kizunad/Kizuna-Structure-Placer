package dev.kizuna.structureplacer.shared;

/**
 * 放置器两个按键的缺省键码（GLFW 键码，和 {@code GLFW.GLFW_KEY_*} 相同）。放在 shared 里，单测不用起客户端就能核对。
 *
 * <p>缺省键避开原版和整合包里已占用的键：原版 26.2 的「快捷操作」和 Combat-UI 的格挡都是 G，Combat-UI 的 R、V，
 * BS3D 的 B，Inventory UI 的 I；医疗附属预定了 N。</p>
 */
public final class PlacerKeyDefaults {
    /** 转向（Shift 反转）。 */
    public static final int ROTATE = 74; // J
    /** 换匹配模式。 */
    public static final int MODE = 72; // H

    private PlacerKeyDefaults() {}
}

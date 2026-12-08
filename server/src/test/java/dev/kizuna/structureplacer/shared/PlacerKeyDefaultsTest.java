package dev.kizuna.structureplacer.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Set;
import org.junit.jupiter.api.Test;

class PlacerKeyDefaultsTest {
    /** 整合包里别处已经缺省占用的键：G（原版快捷操作、Combat-UI 格挡）、R、V、B、I、N（医疗预定）。 */
    private static final Set<Integer> TAKEN = Set.of(71, 82, 86, 66, 73, 78);

    @Test
    void rotateAndModeAvoidKeysTakenElsewhere() {
        // G 键冲突：格挡和蓝图转向缺省都是 G，按一下两边都响（走查 D5）。
        assertFalse(TAKEN.contains(PlacerKeyDefaults.ROTATE), "转向的缺省键和别处撞了");
        assertFalse(TAKEN.contains(PlacerKeyDefaults.MODE), "换模式的缺省键和别处撞了");
        assertEquals(74, PlacerKeyDefaults.ROTATE, "转向缺省应是 J，挨着换模式的 H");
    }
}

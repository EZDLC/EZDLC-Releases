package ezdlc.util.player;

import ezdlc.IMinecraft;
import lombok.Getter;
import lombok.Setter;

public final class TimerUtil implements IMinecraft {
   @Setter
   @Getter
   private static volatile float timer = 1.0f;

    public static void resetTimer() {
      timer = 1.0f;
   }
}

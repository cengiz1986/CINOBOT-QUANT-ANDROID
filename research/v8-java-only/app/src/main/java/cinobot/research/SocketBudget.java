package cinobot.research;
import java.util.ArrayDeque;
/** Monotonic clock inputs from Android. Shared across page/session resets. */
public final class SocketBudget {
 private final ArrayDeque<Long> starts=new ArrayDeque<>();private boolean blocked;
 public synchronized boolean allow(long now,int active){while(!starts.isEmpty()&&now-starts.peekFirst()>=300000)starts.removeFirst();if(blocked||active>=2||starts.size()>=8)return false;starts.addLast(now);return true;}
 public synchronized void rateLimit(){blocked=true;}
 public synchronized boolean blocked(){return blocked;}
}

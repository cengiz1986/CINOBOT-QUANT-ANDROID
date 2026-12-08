import java.io.*;
import java.nio.file.*;
import java.math.*;
import java.util.*;
public class CvdParity {
  static final BigDecimal START=new BigDecimal("1796231100"), END=START.add(new BigDecimal("300")), ONE=BigDecimal.ONE, ZERO=BigDecimal.ZERO;
  static void check(boolean b,String msg){if(!b)throw new IllegalArgumentException(msg);}
  static String s(BigDecimal n){return n.stripTrailingZeros().toPlainString();}
  record Trade(long seq,BigDecimal t,BigDecimal price,BigDecimal q){
    String canonical(){return seq+"\t"+s(t)+"\t"+s(price)+"\t"+s(q);}
  }
  public static void main(String[] args)throws Exception{
    BigDecimal multiplier=new BigDecimal(args[1]);check(multiplier.signum()>0,"multiplier");
    Map<String,TreeMap<Long,Trade>> markets=new LinkedHashMap<>();
    markets.put("S",new TreeMap<>());markets.put("F",new TreeMap<>());
    try(BufferedReader br=Files.newBufferedReader(Path.of(args[0]))){
      String line;while((line=br.readLine())!=null){
        String[] a=line.split("\\t",-1);check(a.length==8&&markets.containsKey(a[0]),"row");
        long id=Long.parseLong(a[1]),seq=Long.parseLong(a[2]);check(id>=0&&seq>=0,"id");
        BigDecimal coarse=new BigDecimal(a[3]),raw=new BigDecimal(a[4]),ms=raw.movePointLeft(3);
        boolean secOK=raw.subtract(coarse).abs().compareTo(ONE)<=0,msOK=ms.subtract(coarse).abs().compareTo(ONE)<=0;
        check(secOK!=msOK,"timestamp");BigDecimal t=secOK?raw:ms;
        if(t.compareTo(START)<0||t.compareTo(END)>=0)continue;
        BigDecimal price=new BigDecimal(a[5]),q=new BigDecimal(a[6]);check(price.signum()>0&&q.signum()!=0,"trade");
        if(a[0].equals("S")){check(q.signum()>0&&(a[7].equals("buy")||a[7].equals("sell")),"side");if(a[7].equals("sell"))q=q.negate();}
        Trade r=new Trade(seq,t,price,q),old=markets.get(a[0]).putIfAbsent(id,r);
        check(old==null||old.canonical().equals(r.canonical()),"duplicate conflict");
      }
    }
    for(var e:markets.entrySet()){
      String m=e.getKey();BigDecimal factor=m.equals("S")?ONE:multiplier;
      BigDecimal[] mins={ZERO,ZERO,ZERO,ZERO,ZERO};
      BigDecimal buy=ZERO,sell=ZERO,qty=ZERO;long prev=-1;
      for(var row:e.getValue().entrySet()){
        Trade r=row.getValue();check(prev<0||r.seq()==prev+1,"gap");prev=r.seq();
        BigDecimal delta=r.price().multiply(r.q()).multiply(factor);qty=qty.add(r.q().abs());
        if(delta.signum()>0)buy=buy.add(delta);else sell=sell.subtract(delta);
        int minute=r.t().subtract(START).divideToIntegralValue(new BigDecimal("60")).intValueExact();mins[minute]=mins[minute].add(delta);
        System.out.println("T\t"+m+"\t"+row.getKey()+"\t"+r.canonical()+"\t"+s(delta));
      }
      System.out.println("S\t"+m+"\t"+e.getValue().size()+"\t"+s(buy)+"\t"+s(sell)+"\t"+s(qty));
      BigDecimal cumulative=ZERO;for(int i=0;i<5;i++){cumulative=cumulative.add(mins[i]);System.out.println("M\t"+m+"\t"+i+"\t"+s(mins[i])+"\t"+s(cumulative));}
    }
  }
}

using DG.Tweening;
using UnityEngine;

public class CannonInfo
{
	public GameObject parent;

	public Transform[] barrels;

	public Transform[] canons;

	public Vector3[] canonScales;

	public DOTweenAnimation[] tweens;

	public CannonInfo(GameObject parent, Transform[] canons, Transform[] barrels)
	{
		this.parent = parent;
		this.barrels = barrels;
		this.canons = canons;
		canonScales = new Vector3[canons.Length];
		tweens = new DOTweenAnimation[canons.Length];
		for (int i = 0; i < canons.Length; i++)
		{
			ref Vector3 reference = ref canonScales[i];
			reference = canons[i].localScale;
			tweens[i] = canons[i].GetComponent<DOTweenAnimation>();
		}
	}
}

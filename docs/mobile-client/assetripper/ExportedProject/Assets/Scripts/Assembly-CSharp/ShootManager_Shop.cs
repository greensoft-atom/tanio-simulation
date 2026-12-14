using DG.Tweening;
using UnityEngine;

public class ShootManager_Shop : MonoBehaviour
{
	[Header("REFERENCES")]
	public Transform barrel;

	public Transform cannon;

	public BasicPoolManager poolManager;

	public DOTweenAnimation cannonTween;

	[Header("Values")]
	public float timeBetweenBullets = 0.5f;

	private float lastShootTime = -100f;

	private float shootY;

	private Vector3 startCannonScale;

	private void Awake()
	{
		shootY = barrel.position.y;
		startCannonScale = cannon.localScale;
	}

	private void Update()
	{
		if (Time.time - lastShootTime >= timeBetweenBullets)
		{
			lastShootTime = Time.time;
			Vector3 position = barrel.position;
			position.y = shootY;
			poolManager.Trigger(position, barrel.rotation, barrel.lossyScale);
			CanonsAnim();
		}
	}

	private void CanonsAnim()
	{
		cannon.localScale = startCannonScale;
		cannonTween.DORestart();
	}
}
